package com.smartslot.admin.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartslot.admin.dto.AdminAiBriefResponse;
import com.smartslot.admin.dto.AdminAiBriefResponse.AiAlert;
import com.smartslot.admin.dto.AdminAskResponse;
import com.smartslot.admin.dto.AdminDashboardResponse;
import com.smartslot.admin.dto.AdminInsightsResponse;
import com.smartslot.admin.dto.AdminInsightsResponse.CategoryInsight;
import com.smartslot.admin.dto.AdminInsightsResponse.DailyTrendPoint;
import com.smartslot.admin.dto.AdminInsightsResponse.OpenComplaintItem;
import com.smartslot.admin.dto.AdminInsightsResponse.PendingShopItem;
import com.smartslot.admin.dto.AdminInsightsResponse.TopShopItem;
import com.smartslot.appointment.entity.AppointmentStatus;
import com.smartslot.appointment.repository.AppointmentRepository;
import com.smartslot.complaint.entity.Complaint;
import com.smartslot.complaint.entity.ComplaintStatus;
import com.smartslot.complaint.repository.ComplaintRepository;
import com.smartslot.shop.entity.ApprovalStatus;
import com.smartslot.shop.entity.Shop;
import com.smartslot.shop.repository.ShopRepository;
import com.smartslot.user.entity.Role;
import com.smartslot.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Computes real-time platform analytics from PostgreSQL (filtered by TODAY, WEEK, or MONTH)
 * and enriches them with Gemini-powered executive briefings and natural-language Q&A via
 * Spring AI. Falls back gracefully to deterministic rule-based insights when AI is disabled
 * or unreachable, ensuring the Admin Dashboard always stays responsive.
 */
@Service
public class AdminAiInsightsService {

    private static final Logger log = LoggerFactory.getLogger(AdminAiInsightsService.class);
    private static final String[] FOUR_HOUR_LABELS = {
            "12–4a", "4–8a", "8–12p", "12–4p", "4–8p", "8–12a"
    };
    private static final Set<String> ALLOWED_ACTION_PATHS = Set.of(
            "/admin/shops",
            "/admin/shops?status=PENDING",
            "/admin/shops?status=APPROVED",
            "/admin/shops?status=REJECTED",
            "/admin/complaints",
            "/admin/appointments",
            "/admin/users",
            "/admin/categories"
    );

    private static final String BRIEF_SYSTEM_PROMPT = """
            You are an executive operations analyst for the SmartSlot multi-vendor appointment booking platform.
            Analyze ONLY the JSON platform metrics snapshot provided by the user (pay attention to the selected
            date range label and period metrics vs all-time totals).
            Never invent, estimate, or alter any number not present in the snapshot.

            Respond with STRICT valid JSON matching this exact schema (no markdown fences, no extra text):
            {
              "headline": "One concise sentence summarizing platform health and activity for the selected range.",
              "highlights": ["2 to 4 crisp, factual findings referencing exact numbers from the snapshot."],
              "alerts": [
                {
                  "severity": "high | medium | low",
                  "title": "Short issue title (max 6 words)",
                  "detail": "One sentence explaining the risk using exact snapshot numbers.",
                  "actionPath": "One of: /admin/shops?status=PENDING, /admin/shops?status=REJECTED, /admin/complaints, /admin/appointments, /admin/users, /admin/categories",
                  "actionLabel": "Short CTA label (2 to 3 words)"
                }
              ],
              "recommendations": ["2 to 3 concrete, actionable next steps for the platform admin."]
            }
            """;

    private static final String ASK_SYSTEM_PROMPT = """
            You are SmartSlot Admin AI Analyst. Answer the administrator's question concisely and
            accurately using ONLY the live platform metrics JSON snapshot provided in the prompt
            (note the selected date range label).
            If a specific metric is not in the snapshot, say so plainly rather than guessing.
            Format clearly with short paragraphs or bullet points and cite exact numbers from the snapshot.
            Do not mention internal SQL, table names, or raw code identifiers.
            """;

    private record DateWindow(
            String key,
            String label,
            LocalDate startDate,
            LocalDate endDateInclusive,
            Instant startInstant,
            Instant endInstantExclusive
    ) {
    }

    private final UserRepository userRepository;
    private final ShopRepository shopRepository;
    private final AppointmentRepository appointmentRepository;
    private final ComplaintRepository complaintRepository;
    private final ObjectProvider<ChatClient.Builder> chatClientBuilderProvider;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final TransactionTemplate readOnlyTx;
    private final String geminiApiKey;
    private final String geminiModel;

    public AdminAiInsightsService(UserRepository userRepository,
                                  ShopRepository shopRepository,
                                  AppointmentRepository appointmentRepository,
                                  ComplaintRepository complaintRepository,
                                  ObjectProvider<ChatClient.Builder> chatClientBuilderProvider,
                                  ObjectMapper objectMapper,
                                  Clock clock,
                                  PlatformTransactionManager transactionManager,
                                  @Value("${spring.ai.google.genai.api-key:}") String geminiApiKey,
                                  @Value("${spring.ai.google.genai.chat.options.model:gemini-3.5-flash-lite}") String geminiModel) {
        this.userRepository = userRepository;
        this.shopRepository = shopRepository;
        this.appointmentRepository = appointmentRepository;
        this.complaintRepository = complaintRepository;
        this.chatClientBuilderProvider = chatClientBuilderProvider;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.readOnlyTx = new TransactionTemplate(transactionManager);
        this.readOnlyTx.setReadOnly(true);
        this.geminiApiKey = geminiApiKey == null ? "" : geminiApiKey.trim();
        this.geminiModel = geminiModel;
    }

    @Transactional(readOnly = true)
    public AdminInsightsResponse buildInsights() {
        return buildInsights("WEEK");
    }

    @Transactional(readOnly = true)
    public AdminInsightsResponse buildInsights(String rawRange) {
        Instant now = Instant.now(clock);
        LocalDate todayUtc = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        DateWindow window = resolveWindow(rawRange, todayUtc);

        Instant dayStart = todayUtc.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant dayEnd = todayUtc.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant sevenDaysAgo = now.minus(Duration.ofDays(7));

        // All-time platform totals (keeps overall queues & scale visible)
        long totalUsers = userRepository.count();
        long totalCustomers = userRepository.countByRole(Role.CUSTOMER);
        long totalShopOwners = userRepository.countByRole(Role.SHOP_OWNER);
        long totalShops = shopRepository.count();
        long pendingShops = shopRepository.countByApprovalStatus(ApprovalStatus.PENDING);
        long approvedShops = shopRepository.countByApprovalStatus(ApprovalStatus.APPROVED);
        long rejectedShops = shopRepository.countByApprovalStatus(ApprovalStatus.REJECTED);
        long totalAppointments = appointmentRepository.count();
        long confirmedAppointments = appointmentRepository.countByStatus(AppointmentStatus.CONFIRMED);
        long completedAppointments = appointmentRepository.countByStatus(AppointmentStatus.COMPLETED);
        long cancelledAppointments = appointmentRepository.countByStatus(AppointmentStatus.CANCELLED);
        long noShowAppointments = appointmentRepository.countByStatus(AppointmentStatus.NO_SHOW);
        long todayAppointments = appointmentRepository.countByStartTimeGreaterThanEqualAndStartTimeLessThan(dayStart, dayEnd);
        long openComplaints = complaintRepository.countByStatus(ComplaintStatus.OPEN);

        long newUsersLast7Days = userRepository.countByCreatedAtGreaterThanEqual(sevenDaysAgo);
        long newShopsLast7Days = shopRepository.countByCreatedAtGreaterThanEqual(sevenDaysAgo);
        long newBookingsLast7Days = appointmentRepository.countByCreatedAtGreaterThanEqual(sevenDaysAgo);

        // Selected date-range metrics
        Instant wStart = window.startInstant();
        Instant wEnd = window.endInstantExclusive();
        long periodUsers = userRepository.countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(wStart, wEnd);
        long periodShops = shopRepository.countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(wStart, wEnd);
        long periodApprovedShops = shopRepository.countByApprovalStatusAndApprovedAtGreaterThanEqualAndApprovedAtLessThan(
                ApprovalStatus.APPROVED, wStart, wEnd);
        long periodAppointments = appointmentRepository.countByStartTimeGreaterThanEqualAndStartTimeLessThan(wStart, wEnd);
        long periodConfirmed = appointmentRepository.countByStatusAndStartTimeGreaterThanEqualAndStartTimeLessThan(AppointmentStatus.CONFIRMED, wStart, wEnd);
        long periodCompleted = appointmentRepository.countByStatusAndStartTimeGreaterThanEqualAndStartTimeLessThan(AppointmentStatus.COMPLETED, wStart, wEnd);
        long periodCancelled = appointmentRepository.countByStatusAndStartTimeGreaterThanEqualAndStartTimeLessThan(AppointmentStatus.CANCELLED, wStart, wEnd);
        long periodNoShow = appointmentRepository.countByStatusAndStartTimeGreaterThanEqualAndStartTimeLessThan(AppointmentStatus.NO_SHOW, wStart, wEnd);
        long periodOpenComplaints = complaintRepository.countByStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(ComplaintStatus.OPEN, wStart, wEnd);

        long settled = periodCompleted + periodCancelled + periodNoShow;
        double completionRate = settled == 0 ? 0.0 : roundOneDecimal((periodCompleted * 100.0) / settled);
        double cancellationRate = periodAppointments == 0 ? 0.0 : roundOneDecimal((periodCancelled * 100.0) / periodAppointments);

        int healthScore = computeHealthScore(pendingShops, openComplaints, cancellationRate, completionRate, settled);

        AdminDashboardResponse summary = new AdminDashboardResponse(
                totalUsers, totalCustomers, totalShopOwners,
                totalShops, pendingShops, approvedShops, rejectedShops,
                totalAppointments, confirmedAppointments, completedAppointments, cancelledAppointments,
                todayAppointments, openComplaints
        );

        List<DailyTrendPoint> trend = buildTrendSeries(window);

        List<CategoryInsight> topCategories = shopRepository.findTopCategoryInsightsInRange(wStart, wEnd, 5).stream()
                .map(c -> new CategoryInsight(
                        c.getCategoryId(),
                        c.getCategoryName(),
                        safeLong(c.getApprovedShops()),
                        safeLong(c.getTotalAppointments())
                ))
                .toList();

        List<TopShopItem> topShops = shopRepository.findTopApprovedShopsInRange(wStart, wEnd, 5).stream()
                .map(s -> new TopShopItem(
                        s.getShopId(),
                        s.getShopName(),
                        s.getCategoryName(),
                        s.getAvgRating() == null ? BigDecimal.ZERO : s.getAvgRating(),
                        s.getReviewCount() == null ? 0 : s.getReviewCount(),
                        safeLong(s.getTotalAppointments()),
                        safeLong(s.getOpenComplaints())
                ))
                .toList();

        List<PendingShopItem> pendingPreview = shopRepository
                .findByApprovalStatus(ApprovalStatus.PENDING,
                        PageRequest.of(0, 5, Sort.by(Sort.Direction.DESC, "createdAt")))
                .getContent().stream()
                .map(this::toPendingItem)
                .toList();

        List<OpenComplaintItem> openComplaintsPreview = complaintRepository
                .findByOptionalStatus(ComplaintStatus.OPEN, PageRequest.of(0, 5))
                .getContent().stream()
                .map(this::toComplaintItem)
                .toList();

        return new AdminInsightsResponse(
                window.key(),
                window.label(),
                window.startDate(),
                window.endDateInclusive(),
                summary,
                periodUsers,
                periodShops,
                periodApprovedShops,
                periodAppointments,
                periodConfirmed,
                periodCompleted,
                periodCancelled,
                periodNoShow,
                periodOpenComplaints,
                noShowAppointments,
                newUsersLast7Days,
                newShopsLast7Days,
                newBookingsLast7Days,
                completionRate,
                cancellationRate,
                healthScore,
                trend,
                topCategories,
                topShops,
                pendingPreview,
                openComplaintsPreview,
                now
        );
    }

    public AdminAiBriefResponse generateAiBrief() {
        return generateAiBrief("WEEK");
    }

    public AdminAiBriefResponse generateAiBrief(String rawRange) {
        // Execute DB snapshot in its own read-only transaction (avoids Spring self-invocation
        // bypassing @Transactional AND releases the DB connection before calling Gemini)
        AdminInsightsResponse insights = readOnlyTx.execute(status -> buildInsights(rawRange));
        ChatClient client = createChatClientOrNull(BRIEF_SYSTEM_PROMPT);
        if (client == null) {
            return buildRuleBasedBrief(insights);
        }

        try {
            String snapshotJson = objectMapper.writeValueAsString(toPromptSnapshot(insights));
            String raw = client.prompt()
                    .user("Generate an executive briefing for range \"" + insights.rangeLabel()
                            + "\" from this live SmartSlot metrics snapshot:\n" + snapshotJson)
                    .call()
                    .content();

            if (raw == null || raw.isBlank()) {
                return buildRuleBasedBrief(insights);
            }
            return parseAiBrief(raw, insights);
        } catch (Exception ex) {
            log.warn("Gemini AI brief generation failed; falling back to live summary: {}", ex.getMessage());
            return buildRuleBasedBrief(insights);
        }
    }

    public AdminAskResponse askPlatformData(String question, String rawRange) {
        AdminInsightsResponse insights = readOnlyTx.execute(status -> buildInsights(rawRange));
        ChatClient client = createChatClientOrNull(ASK_SYSTEM_PROMPT);
        if (client == null) {
            return new AdminAskResponse(buildFallbackAnswer(question, insights), false, "live-rules", Instant.now(clock));
        }

        try {
            String snapshotJson = objectMapper.writeValueAsString(toPromptSnapshot(insights));
            String prompt = """
                    Selected date range: %s (%s to %s)
                    Live SmartSlot platform metrics snapshot (JSON):
                    %s

                    Administrator question: %s
                    """.formatted(
                    insights.rangeLabel(),
                    insights.rangeStart(),
                    insights.rangeEnd(),
                    snapshotJson,
                    question.trim()
            );

            String answer = client.prompt()
                    .user(prompt)
                    .call()
                    .content();

            if (answer == null || answer.isBlank()) {
                return new AdminAskResponse(buildFallbackAnswer(question, insights), false, "live-rules", Instant.now(clock));
            }
            return new AdminAskResponse(answer.trim(), true, geminiModel, Instant.now(clock));
        } catch (Exception ex) {
            log.warn("Gemini admin analytics Q&A failed; falling back to rule summary: {}", ex.getMessage());
            return new AdminAskResponse(buildFallbackAnswer(question, insights), false, "live-rules", Instant.now(clock));
        }
    }

    private DateWindow resolveWindow(String rawRange, LocalDate todayUtc) {
        String key = rawRange == null ? "WEEK" : rawRange.trim().toUpperCase(Locale.ROOT);
        return switch (key) {
            case "TODAY" -> new DateWindow(
                    "TODAY",
                    "Today",
                    todayUtc,
                    todayUtc,
                    todayUtc.atStartOfDay(ZoneOffset.UTC).toInstant(),
                    todayUtc.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()
            );
            case "MONTH" -> {
                LocalDate first = todayUtc.withDayOfMonth(1);
                LocalDate nextMonth = first.plusMonths(1);
                String monthName = first.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
                yield new DateWindow(
                        "MONTH",
                        "This Month (" + monthName + ")",
                        first,
                        nextMonth.minusDays(1),
                        first.atStartOfDay(ZoneOffset.UTC).toInstant(),
                        nextMonth.atStartOfDay(ZoneOffset.UTC).toInstant()
                );
            }
            default -> {
                LocalDate start = todayUtc.minusDays(6);
                yield new DateWindow(
                        "WEEK",
                        "This Week (Last 7 Days)",
                        start,
                        todayUtc,
                        start.atStartOfDay(ZoneOffset.UTC).toInstant(),
                        todayUtc.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()
                );
            }
        };
    }

    private List<DailyTrendPoint> buildTrendSeries(DateWindow window) {
        if ("TODAY".equals(window.key())) {
            long[] total = new long[6];
            long[] comp = new long[6];
            long[] canc = new long[6];
            long[] conf = new long[6];
            for (AppointmentRepository.HourlyBookingCountProjection row :
                    appointmentRepository.findFourHourBookingCounts(window.startInstant(), window.endInstantExclusive())) {
                int bucket = row.getHourBucket() == null ? -1 : row.getHourBucket();
                if (bucket >= 0 && bucket < 6) {
                    total[bucket] = safeLong(row.getTotalCount());
                    comp[bucket] = safeLong(row.getCompletedCount());
                    canc[bucket] = safeLong(row.getCancelledCount());
                    conf[bucket] = safeLong(row.getConfirmedCount());
                }
            }
            List<DailyTrendPoint> points = new ArrayList<>(6);
            for (int i = 0; i < 6; i++) {
                points.add(new DailyTrendPoint(window.startDate(), FOUR_HOUR_LABELS[i], total[i], comp[i], canc[i], conf[i]));
            }
            return points;
        }

        if ("MONTH".equals(window.key())) {
            List<AppointmentRepository.DailyBookingCountProjection> rows =
                    appointmentRepository.findDailyBookingCounts(window.startInstant(), window.endInstantExclusive());
            int lastDay = window.endDateInclusive().getDayOfMonth();
            String shortMonth = window.startDate().getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH);

            // Group days into clean weekly buckets: 1-7, 8-14, 15-21, 22-28, 29-end
            int numBuckets = (int) Math.ceil(lastDay / 7.0);
            long[] total = new long[numBuckets];
            long[] comp = new long[numBuckets];
            long[] canc = new long[numBuckets];
            long[] conf = new long[numBuckets];
            for (AppointmentRepository.DailyBookingCountProjection row : rows) {
                if (row.getDay() == null) continue;
                int idx = Math.min(numBuckets - 1, (row.getDay().getDayOfMonth() - 1) / 7);
                total[idx] += safeLong(row.getTotalCount());
                comp[idx] += safeLong(row.getCompletedCount());
                canc[idx] += safeLong(row.getCancelledCount());
                conf[idx] += safeLong(row.getConfirmedCount());
            }
            List<DailyTrendPoint> points = new ArrayList<>(numBuckets);
            for (int i = 0; i < numBuckets; i++) {
                int dStart = i * 7 + 1;
                int dEnd = Math.min(lastDay, dStart + 6);
                LocalDate bucketDate = window.startDate().withDayOfMonth(dStart);
                String label = shortMonth + " " + dStart + (dEnd > dStart ? "–" + dEnd : "");
                points.add(new DailyTrendPoint(bucketDate, label, total[i], comp[i], canc[i], conf[i]));
            }
            return points;
        }

        // Default WEEK: contiguous 7 daily buckets
        Map<LocalDate, DailyTrendPoint> trendMap = new LinkedHashMap<>();
        LocalDate cursor = window.startDate();
        while (!cursor.isAfter(window.endDateInclusive())) {
            String label = cursor.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH);
            trendMap.put(cursor, new DailyTrendPoint(cursor, label, 0, 0, 0, 0));
            cursor = cursor.plusDays(1);
        }
        for (AppointmentRepository.DailyBookingCountProjection row :
                appointmentRepository.findDailyBookingCounts(window.startInstant(), window.endInstantExclusive())) {
            if (row.getDay() != null && trendMap.containsKey(row.getDay())) {
                String label = row.getDay().getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH);
                trendMap.put(row.getDay(), new DailyTrendPoint(
                        row.getDay(),
                        label,
                        safeLong(row.getTotalCount()),
                        safeLong(row.getCompletedCount()),
                        safeLong(row.getCancelledCount()),
                        safeLong(row.getConfirmedCount())
                ));
            }
        }
        return new ArrayList<>(trendMap.values());
    }

    private ChatClient createChatClientOrNull(String systemPrompt) {
        if (geminiApiKey.isEmpty()) {
            return null;
        }
        ChatClient.Builder builder = chatClientBuilderProvider.getIfAvailable();
        if (builder == null) {
            return null;
        }
        return builder.defaultSystem(systemPrompt).build();
    }

    private AdminAiBriefResponse parseAiBrief(String raw, AdminInsightsResponse insights) throws Exception {
        String cleaned = stripJsonFences(raw);
        JsonNode root = objectMapper.readTree(cleaned);

        String headline = root.path("headline").asText("").trim();
        if (headline.isEmpty()) {
            return buildRuleBasedBrief(insights);
        }

        List<String> highlights = readStringList(root.path("highlights"), 4);
        List<String> recommendations = readStringList(root.path("recommendations"), 4);
        List<AiAlert> alerts = new ArrayList<>();
        JsonNode alertsNode = root.path("alerts");
        if (alertsNode.isArray()) {
            for (JsonNode node : alertsNode) {
                if (alerts.size() >= 4) break;
                String title = node.path("title").asText("").trim();
                String detail = node.path("detail").asText("").trim();
                if (title.isEmpty() || detail.isEmpty()) continue;
                String severity = normalizeSeverity(node.path("severity").asText("low"));
                String path = node.path("actionPath").asText("/admin/shops").trim();
                if (!ALLOWED_ACTION_PATHS.contains(path)) {
                    path = "/admin/shops";
                }
                String label = node.path("actionLabel").asText("View").trim();
                alerts.add(new AiAlert(severity, title, detail, path, label.isEmpty() ? "View" : label));
            }
        }

        return new AdminAiBriefResponse(
                headline,
                insights.healthScore(),
                highlights.isEmpty() ? buildRuleBasedBrief(insights).highlights() : highlights,
                alerts,
                recommendations.isEmpty() ? buildRuleBasedBrief(insights).recommendations() : recommendations,
                true,
                geminiModel,
                Instant.now(clock)
        );
    }

    private AdminAiBriefResponse buildRuleBasedBrief(AdminInsightsResponse i) {
        AdminDashboardResponse s = i.summary();
        String headline = i.rangeLabel() + ": " + i.periodAppointments() + " appointment(s), "
                + i.periodUsers() + " new user(s), and platform health at " + i.healthScore() + "/100.";

        List<String> highlights = new ArrayList<>();
        highlights.add(i.periodAppointments() + " appointment(s) scheduled in " + i.rangeLabel()
                + " (" + i.periodCompleted() + " completed, " + i.periodConfirmed() + " confirmed).");
        highlights.add(i.periodUsers() + " new user(s) and " + i.periodShops() + " new shop(s) joined in " + i.rangeLabel()
                + " (" + s.totalUsers() + " users / " + s.approvedShops() + " approved shops total).");
        if (!i.topCategories().isEmpty()) {
            CategoryInsight top = i.topCategories().get(0);
            highlights.add("Top category in " + i.rangeLabel() + " is " + top.categoryName()
                    + " with " + top.totalAppointments() + " booking(s).");
        }

        List<AiAlert> alerts = new ArrayList<>();
        if (s.pendingShops() > 0) {
            alerts.add(new AiAlert(
                    s.pendingShops() >= 3 ? "high" : "medium",
                    "Pending shop approvals",
                    s.pendingShops() + " submitted shop(s) are waiting for verification before customers can book.",
                    "/admin/shops?status=PENDING",
                    "Review Queue"
            ));
        }
        if (s.openComplaints() > 0) {
            alerts.add(new AiAlert(
                    "high",
                    "Open customer complaints",
                    s.openComplaints() + " unresolved complaint(s) platform-wide (" + i.periodOpenComplaints() + " filed in " + i.rangeLabel() + ").",
                    "/admin/complaints",
                    "Open Complaints"
            ));
        }
        if (i.cancellationRate() >= 15.0 && i.periodAppointments() >= 5) {
            alerts.add(new AiAlert(
                    "medium",
                    "Elevated cancellation rate",
                    "Cancellation rate is " + i.cancellationRate() + "% across " + i.periodAppointments() + " bookings in " + i.rangeLabel() + ".",
                    "/admin/appointments",
                    "Inspect Bookings"
            ));
        }
        if (alerts.isEmpty()) {
            alerts.add(new AiAlert(
                    "low",
                    "Queues are clear",
                    "All shop submissions and complaints are currently cleared.",
                    "/admin/shops",
                    "View Shops"
            ));
        }

        List<String> recommendations = new ArrayList<>();
        if (s.pendingShops() > 0) {
            recommendations.add("Clear the " + s.pendingShops() + " pending shop submission(s) so new vendors can go live faster.");
        }
        if (s.openComplaints() > 0) {
            recommendations.add("Resolve open complaints and check whether any shop shows repeat issues.");
        }
        recommendations.add("Compare Today, This Week, and This Month views to spot demand spikes across categories.");

        return new AdminAiBriefResponse(
                headline,
                i.healthScore(),
                highlights,
                alerts,
                recommendations,
                false,
                "live-rules",
                Instant.now(clock)
        );
    }

    private String buildFallbackAnswer(String question, AdminInsightsResponse i) {
        AdminDashboardResponse s = i.summary();
        String q = question == null ? "" : question.toLowerCase();
        if (q.contains("attention") || q.contains("pending") || q.contains("complaint") || q.contains("risk")) {
            return "For " + i.rangeLabel() + ": " + i.periodOpenComplaints() + " new open complaint(s) filed. "
                    + "Platform-wide backlog: " + s.pendingShops() + " pending shop approval(s), "
                    + s.openComplaints() + " open complaint(s), and "
                    + s.rejectedShops() + " rejected shop(s). Health score is " + i.healthScore() + "/100.";
        }
        if (q.contains("cancel") || q.contains("completion") || q.contains("rate")) {
            return "In " + i.rangeLabel() + " (" + i.periodAppointments() + " appointments): "
                    + i.periodConfirmed() + " confirmed, "
                    + i.periodCompleted() + " completed, "
                    + i.periodCancelled() + " cancelled (" + i.cancellationRate() + "%), and "
                    + i.periodNoShow() + " no-show(s). Completion rate on settled bookings is "
                    + i.completionRate() + "%.";
        }
        if (q.contains("categor")) {
            if (i.topCategories().isEmpty()) {
                return "No category data is available yet.";
            }
            StringBuilder sb = new StringBuilder("Top categories for " + i.rangeLabel() + ":\n");
            for (CategoryInsight c : i.topCategories()) {
                sb.append("- ").append(c.categoryName()).append(": ")
                        .append(c.approvedShops()).append(" approved shop(s), ")
                        .append(c.totalAppointments()).append(" booking(s)\n");
            }
            return sb.toString().trim();
        }
        return i.rangeLabel() + " snapshot (Health " + i.healthScore() + "/100):\n"
                + "- New users: " + i.periodUsers() + " (" + s.totalUsers() + " total)\n"
                + "- New shops: " + i.periodShops() + " (" + s.approvedShops() + " approved, " + s.pendingShops() + " pending)\n"
                + "- Appointments: " + i.periodAppointments() + " (" + i.periodCompleted() + " completed, " + i.periodCancelled() + " cancelled / " + i.cancellationRate() + "%)\n"
                + "- Open complaints: " + i.periodOpenComplaints() + " in range (" + s.openComplaints() + " total open)";
    }

    private Map<String, Object> toPromptSnapshot(AdminInsightsResponse i) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("range", i.range());
        map.put("rangeLabel", i.rangeLabel());
        map.put("rangeStart", i.rangeStart());
        map.put("rangeEnd", i.rangeEnd());
        map.put("healthScore", i.healthScore());
        map.put("periodMetrics", Map.ofEntries(
                Map.entry("newUsers", i.periodUsers()),
                Map.entry("newShops", i.periodShops()),
                Map.entry("approvedShops", i.periodApprovedShops()),
                Map.entry("appointments", i.periodAppointments()),
                Map.entry("confirmed", i.periodConfirmed()),
                Map.entry("completed", i.periodCompleted()),
                Map.entry("cancelled", i.periodCancelled()),
                Map.entry("noShow", i.periodNoShow()),
                Map.entry("newOpenComplaints", i.periodOpenComplaints()),
                Map.entry("completionRatePercent", i.completionRate()),
                Map.entry("cancellationRatePercent", i.cancellationRate())
        ));
        map.put("allTimeSummary", i.summary());
        map.put("trendSeries", i.dailyTrend());
        map.put("topCategoriesInRange", i.topCategories());
        map.put("topShopsInRange", i.topShops());
        return map;
    }

    private PendingShopItem toPendingItem(Shop shop) {
        String loc = String.join(", ",
                List.of(shop.getArea(), shop.getCity()).stream()
                        .filter(v -> v != null && !v.isBlank())
                        .toList());
        return new PendingShopItem(
                shop.getId(),
                shop.getName(),
                shop.getCategory() == null ? "Uncategorized" : shop.getCategory().getName(),
                shop.getOwner() == null ? "—" : shop.getOwner().getFullName(),
                loc,
                shop.getCreatedAt()
        );
    }

    private OpenComplaintItem toComplaintItem(Complaint c) {
        return new OpenComplaintItem(
                c.getId(),
                c.getShop().getId(),
                c.getShop().getName(),
                c.getCategory().name(),
                c.getDescription(),
                c.getCreatedAt()
        );
    }

    private int computeHealthScore(long pendingShops,
                                   long openComplaints,
                                   double cancellationRate,
                                   double completionRate,
                                   long settledCount) {
        int score = 100;
        score -= (int) Math.min(25, pendingShops * 5);
        score -= (int) Math.min(30, openComplaints * 8);
        if (cancellationRate > 10.0) {
            score -= (int) Math.min(20, Math.round((cancellationRate - 10.0) * 0.8));
        }
        if (settledCount >= 5 && completionRate < 75.0) {
            score -= (int) Math.min(15, Math.round((75.0 - completionRate) * 0.4));
        }
        return Math.max(15, Math.min(100, score));
    }

    private static List<String> readStringList(JsonNode node, int maxItems) {
        List<String> list = new ArrayList<>();
        if (node != null && node.isArray()) {
            for (JsonNode item : node) {
                if (list.size() >= maxItems) break;
                String text = item.asText("").trim();
                if (!text.isEmpty()) list.add(text);
            }
        }
        return list;
    }

    private static String normalizeSeverity(String raw) {
        return switch (raw == null ? "" : raw.trim().toLowerCase()) {
            case "high", "critical" -> "high";
            case "medium", "warning" -> "medium";
            default -> "low";
        };
    }

    private static String stripJsonFences(String raw) {
        String s = raw.trim();
        if (s.startsWith("```")) {
            int firstNewline = s.indexOf('\n');
            if (firstNewline >= 0) {
                s = s.substring(firstNewline + 1);
            }
            if (s.endsWith("```")) {
                s = s.substring(0, s.length() - 3);
            }
        }
        int start = s.indexOf('{');
        int end = s.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return s.substring(start, end + 1);
        }
        return s.trim();
    }

    private static long safeLong(Long value) {
        return value == null ? 0L : value;
    }

    private static double roundOneDecimal(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
