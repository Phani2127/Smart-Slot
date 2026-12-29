import React, { useEffect, useState } from 'react';
import { useSelector } from 'react-redux';
import { Link } from 'react-router-dom';
import { Plus, Save, Store, Trash2 } from 'lucide-react';
import { selectSelectedOwnerShop } from '../../features/shops/shopsSlice';
import { ownerApi } from '../../api/ownerApi';
import Button from '../../components/common/Button';
import EmptyState from '../../components/common/EmptyState';
import ErrorBanner from '../../components/common/ErrorBanner';
import Spinner from '../../components/common/Spinner';
import { useToast } from '../../components/common/ToastContext';
import { formatDateTime, getDayName, toShortTime } from '../../utils/dateTime';
import { extractErrorMessage } from '../../utils/errorUtils';

const DEFAULT_WEEK = [1, 2, 3, 4, 5, 6, 7].map((dayOfWeek) => ({
  dayOfWeek,
  openTime: '09:00',
  closeTime: '19:00',
  isClosed: dayOfWeek === 7,
  startTime: '09:00',
  endTime: '19:00',
  isWorking: dayOfWeek !== 7,
}));

export default function OwnerAvailabilityPage() {
  const activeShop = useSelector(selectSelectedOwnerShop);
  const toast = useToast();

  const [scope, setScope] = useState('shop'); // 'shop' or employeeId
  const [employees, setEmployees] = useState([]);
  const [hours, setHours] = useState(DEFAULT_WEEK);
  const [breaks, setBreaks] = useState([]);
  const [holidays, setHolidays] = useState([]);
  const [blockedTimes, setBlockedTimes] = useState([]);
  const [loading, setLoading] = useState(false);
  const [savingHours, setSavingHours] = useState(false);
  const [error, setError] = useState(null);

  // Forms
  const [newBreak, setNewBreak] = useState({
    dayOfWeek: 1,
    startTime: '13:00',
    endTime: '14:00',
    label: 'Lunch break',
  });
  const [newHoliday, setNewHoliday] = useState({
    holidayDate: '',
    reason: '',
    isRecurringYearly: false,
  });
  const [newBlocked, setNewBlocked] = useState({
    startTime: '',
    endTime: '',
    reason: '',
  });

  useEffect(() => {
    if (!activeShop?.id) return;
    ownerApi
      .listEmployees(activeShop.id)
      .then((data) => setEmployees(Array.isArray(data) ? data : data?.content || []))
      .catch(() => {});
  }, [activeShop?.id]);

  const loadAvailability = () => {
    if (!activeShop?.id) return;
    setLoading(true);
    setError(null);

    if (scope === 'shop') {
      Promise.all([
        ownerApi.getShopWorkingHours(activeShop.id).catch(() => []),
        ownerApi.listShopBreaks(activeShop.id).catch(() => []),
        ownerApi.listShopHolidays(activeShop.id).catch(() => []),
        ownerApi.listBlockedTimes(activeShop.id).catch(() => []),
      ])
        .then(([hrs, brks, hols, blks]) => {
          const hrList = Array.isArray(hrs) ? hrs : [];
          setHours(
            [1, 2, 3, 4, 5, 6, 7].map((day) => {
              const found = hrList.find((h) => h.dayOfWeek === day);
              return found
                ? {
                    dayOfWeek: day,
                    isClosed: Boolean(found.isClosed ?? found.closed),
                    openTime: toShortTime(found.openTime) || '09:00',
                    closeTime: toShortTime(found.closeTime) || '19:00',
                  }
                : {
                    dayOfWeek: day,
                    isClosed: day === 7,
                    openTime: '09:00',
                    closeTime: '19:00',
                  };
            })
          );
          setBreaks(Array.isArray(brks) ? brks : []);
          setHolidays(Array.isArray(hols) ? hols : []);
          setBlockedTimes(Array.isArray(blks) ? blks : []);
        })
        .catch((err) => setError(extractErrorMessage(err)))
        .finally(() => setLoading(false));
    } else {
      Promise.all([
        ownerApi.getEmployeeWorkingHours(activeShop.id, scope).catch(() => []),
        ownerApi.listEmployeeBreaks(activeShop.id, scope).catch(() => []),
        ownerApi.listEmployeeHolidays(activeShop.id, scope).catch(() => []),
      ])
        .then(([hrs, brks, hols]) => {
          const hrList = Array.isArray(hrs) ? hrs : [];
          setHours(
            [1, 2, 3, 4, 5, 6, 7].map((day) => {
              const found = hrList.find((h) => h.dayOfWeek === day);
              return found
                ? {
                    dayOfWeek: day,
                    isWorking: Boolean(found.isWorking ?? found.working ?? true),
                    startTime: toShortTime(found.startTime) || '09:00',
                    endTime: toShortTime(found.endTime) || '19:00',
                  }
                : {
                    dayOfWeek: day,
                    isWorking: day !== 7,
                    startTime: '09:00',
                    endTime: '19:00',
                  };
            })
          );
          setBreaks(Array.isArray(brks) ? brks : []);
          setHolidays(Array.isArray(hols) ? hols : []);
        })
        .catch((err) => setError(extractErrorMessage(err)))
        .finally(() => setLoading(false));
    }
  };

  useEffect(() => {
    loadAvailability();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [activeShop?.id, scope]);

  const handleSaveHours = async () => {
    if (!activeShop?.id) return;
    setSavingHours(true);
    try {
      if (scope === 'shop') {
        const payload = hours.map((h) => ({
          dayOfWeek: h.dayOfWeek,
          closed: Boolean(h.isClosed),
          isClosed: Boolean(h.isClosed),
          openTime: h.isClosed ? null : h.openTime,
          closeTime: h.isClosed ? null : h.closeTime,
        }));
        await ownerApi.updateShopWorkingHours(activeShop.id, payload);
      } else {
        const payload = hours.map((h) => ({
          dayOfWeek: h.dayOfWeek,
          working: Boolean(h.isWorking),
          isWorking: Boolean(h.isWorking),
          startTime: h.isWorking ? h.startTime : null,
          endTime: h.isWorking ? h.endTime : null,
        }));
        await ownerApi.updateEmployeeWorkingHours(activeShop.id, scope, payload);
      }
      toast.success('Working hours saved!');
      loadAvailability();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Failed to save working hours.'));
    } finally {
      setSavingHours(false);
    }
  };

  const handleAddBreak = async (e) => {
    e.preventDefault();
    try {
      if (scope === 'shop') {
        await ownerApi.createShopBreak(activeShop.id, {
          ...newBreak,
          dayOfWeek: Number(newBreak.dayOfWeek),
        });
      } else {
        await ownerApi.createEmployeeBreak(activeShop.id, scope, {
          ...newBreak,
          dayOfWeek: Number(newBreak.dayOfWeek),
        });
      }
      toast.success('Break added.');
      loadAvailability();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Could not add break.'));
    }
  };

  const handleDeleteBreak = async (breakId) => {
    try {
      if (scope === 'shop') await ownerApi.deleteShopBreak(activeShop.id, breakId);
      else await ownerApi.deleteEmployeeBreak(activeShop.id, scope, breakId);
      toast.success('Break removed.');
      loadAvailability();
    } catch (err) {
      toast.error(extractErrorMessage(err));
    }
  };

  const handleAddHoliday = async (e) => {
    e.preventDefault();
    if (!newHoliday.holidayDate) return;
    try {
      if (scope === 'shop') {
        await ownerApi.createShopHoliday(activeShop.id, newHoliday);
      } else {
        await ownerApi.createEmployeeHoliday(activeShop.id, scope, {
          holidayDate: newHoliday.holidayDate,
          reason: newHoliday.reason,
        });
      }
      setNewHoliday({ holidayDate: '', reason: '', isRecurringYearly: false });
      toast.success('Holiday added.');
      loadAvailability();
    } catch (err) {
      toast.error(extractErrorMessage(err));
    }
  };

  const handleDeleteHoliday = async (holidayId) => {
    try {
      if (scope === 'shop') await ownerApi.deleteShopHoliday(activeShop.id, holidayId);
      else await ownerApi.deleteEmployeeHoliday(activeShop.id, scope, holidayId);
      toast.success('Holiday removed.');
      loadAvailability();
    } catch (err) {
      toast.error(extractErrorMessage(err));
    }
  };

  const handleAddBlocked = async (e) => {
    e.preventDefault();
    if (!newBlocked.startTime || !newBlocked.endTime) return;
    try {
      await ownerApi.createBlockedTime(activeShop.id, {
        employeeId: scope === 'shop' ? null : scope,
        startTime: new Date(newBlocked.startTime).toISOString(),
        endTime: new Date(newBlocked.endTime).toISOString(),
        reason: newBlocked.reason.trim(),
      });
      setNewBlocked({ startTime: '', endTime: '', reason: '' });
      toast.success('Blocked time added.');
      loadAvailability();
    } catch (err) {
      toast.error(extractErrorMessage(err));
    }
  };

  const handleDeleteBlocked = async (id) => {
    try {
      await ownerApi.deleteBlockedTime(activeShop.id, id);
      toast.success('Blocked time removed.');
      loadAvailability();
    } catch (err) {
      toast.error(extractErrorMessage(err));
    }
  };

  if (!activeShop) {
    return (
      <EmptyState
        icon={Store}
        title="No shop selected"
        action={
          <Link to="/owner/shops" className="btn-primary">
            Go to My Shops
          </Link>
        }
      />
    );
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-extrabold text-slate-900">Availability &amp; Hours</h1>
          <p className="mt-1 text-sm text-slate-500">
            Configure weekly schedules, recurring breaks, holidays, and one-off blocked times.
          </p>
        </div>
        <select
          value={scope}
          onChange={(e) => setScope(e.target.value)}
          className="input-field w-full sm:w-64"
        >
          <option value="shop">Shop-wide Schedule</option>
          {employees.map((emp) => (
            <option key={emp.id} value={emp.id}>
              Staff: {emp.fullName}
            </option>
          ))}
        </select>
      </div>

      <ErrorBanner message={error} onRetry={loadAvailability} />

      {loading ? (
        <Spinner label="Loading schedule..." />
      ) : (
        <div className="space-y-6">
          {/* Weekly working hours */}
          <div className="card p-5">
            <div className="mb-4 flex items-center justify-between gap-3">
              <h2 className="text-base font-bold text-slate-900">Weekly Working Hours</h2>
              <Button size="sm" icon={Save} loading={savingHours} onClick={handleSaveHours}>
                Save Hours
              </Button>
            </div>
            <div className="divide-y divide-slate-100">
              {hours.map((row, idx) => {
                const isOff = scope === 'shop' ? row.isClosed : !row.isWorking;
                return (
                  <div
                    key={row.dayOfWeek}
                    className="grid grid-cols-1 items-center gap-3 py-3 sm:grid-cols-12"
                  >
                    <div className="font-semibold text-slate-800 sm:col-span-3">
                      {getDayName(row.dayOfWeek)}
                    </div>
                    <label className="flex items-center gap-2 text-sm text-slate-600 sm:col-span-3">
                      <input
                        type="checkbox"
                        checked={!isOff}
                        onChange={(e) => {
                          const checked = e.target.checked;
                          setHours((prev) =>
                            prev.map((item, i) =>
                              i === idx
                                ? scope === 'shop'
                                  ? { ...item, isClosed: !checked }
                                  : { ...item, isWorking: checked }
                                : item
                            )
                          );
                        }}
                        className="rounded border-slate-300 text-brand-violet"
                      />
                      {isOff ? 'Closed / Off' : 'Open'}
                    </label>
                    {!isOff ? (
                      <div className="flex items-center gap-2 sm:col-span-6">
                        <input
                          type="time"
                          value={scope === 'shop' ? row.openTime : row.startTime}
                          onChange={(e) => {
                            const val = e.target.value;
                            setHours((prev) =>
                              prev.map((item, i) =>
                                i === idx
                                  ? scope === 'shop'
                                    ? { ...item, openTime: val }
                                    : { ...item, startTime: val }
                                  : item
                              )
                            );
                          }}
                          className="input-field py-1.5 text-sm"
                        />
                        <span className="text-xs text-slate-400">to</span>
                        <input
                          type="time"
                          value={scope === 'shop' ? row.closeTime : row.endTime}
                          onChange={(e) => {
                            const val = e.target.value;
                            setHours((prev) =>
                              prev.map((item, i) =>
                                i === idx
                                  ? scope === 'shop'
                                    ? { ...item, closeTime: val }
                                    : { ...item, endTime: val }
                                  : item
                              )
                            );
                          }}
                          className="input-field py-1.5 text-sm"
                        />
                      </div>
                    ) : (
                      <div className="text-xs italic text-slate-400 sm:col-span-6">
                        No slots generated on this day
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
          </div>

          <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
            {/* Recurring Breaks */}
            <div className="card p-5">
              <h2 className="mb-3 text-base font-bold text-slate-900">Recurring Weekly Breaks</h2>
              <form onSubmit={handleAddBreak} className="mb-4 grid grid-cols-2 gap-2 sm:grid-cols-4">
                <select
                  value={newBreak.dayOfWeek}
                  onChange={(e) => setNewBreak((p) => ({ ...p, dayOfWeek: e.target.value }))}
                  className="input-field py-2 text-xs"
                >
                  {[1, 2, 3, 4, 5, 6, 7].map((d) => (
                    <option key={d} value={d}>
                      {getDayName(d)}
                    </option>
                  ))}
                </select>
                <input
                  type="time"
                  value={newBreak.startTime}
                  onChange={(e) => setNewBreak((p) => ({ ...p, startTime: e.target.value }))}
                  className="input-field py-2 text-xs"
                />
                <input
                  type="time"
                  value={newBreak.endTime}
                  onChange={(e) => setNewBreak((p) => ({ ...p, endTime: e.target.value }))}
                  className="input-field py-2 text-xs"
                />
                <Button type="submit" size="sm" icon={Plus}>
                  Add
                </Button>
                <input
                  type="text"
                  placeholder="Label (e.g. Lunch)"
                  value={newBreak.label}
                  onChange={(e) => setNewBreak((p) => ({ ...p, label: e.target.value }))}
                  className="input-field col-span-2 py-2 text-xs sm:col-span-4"
                />
              </form>
              <div className="divide-y divide-slate-100">
                {breaks.length === 0 ? (
                  <p className="py-3 text-xs text-slate-400">No breaks configured.</p>
                ) : (
                  breaks.map((b) => (
                    <div key={b.id} className="flex items-center justify-between py-2.5 text-sm">
                      <div>
                        <span className="font-semibold text-slate-800">
                          {getDayName(b.dayOfWeek)}
                        </span>{' '}
                        <span className="text-xs text-slate-500">
                          {toShortTime(b.startTime)} – {toShortTime(b.endTime)}
                        </span>
                        {b.label && (
                          <span className="ml-2 rounded bg-slate-100 px-1.5 py-0.5 text-[11px] text-slate-600">
                            {b.label}
                          </span>
                        )}
                      </div>
                      <button
                        type="button"
                        onClick={() => handleDeleteBreak(b.id)}
                        className="rounded p-1 text-slate-400 hover:bg-rose-50 hover:text-rose-600"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    </div>
                  ))
                )}
              </div>
            </div>

            {/* Holidays */}
            <div className="card p-5">
              <h2 className="mb-3 text-base font-bold text-slate-900">Holidays &amp; Days Off</h2>
              <form onSubmit={handleAddHoliday} className="mb-4 space-y-2">
                <div className="grid grid-cols-1 gap-2 sm:grid-cols-3">
                  <input
                    type="date"
                    required
                    value={newHoliday.holidayDate}
                    onChange={(e) => setNewHoliday((p) => ({ ...p, holidayDate: e.target.value }))}
                    className="input-field py-2 text-xs"
                  />
                  <input
                    type="text"
                    placeholder="Reason (e.g. Festival)"
                    value={newHoliday.reason}
                    onChange={(e) => setNewHoliday((p) => ({ ...p, reason: e.target.value }))}
                    className="input-field py-2 text-xs sm:col-span-2"
                  />
                </div>
                <div className="flex items-center justify-between">
                  {scope === 'shop' ? (
                    <label className="flex items-center gap-1.5 text-xs text-slate-600">
                      <input
                        type="checkbox"
                        checked={newHoliday.isRecurringYearly}
                        onChange={(e) =>
                          setNewHoliday((p) => ({ ...p, isRecurringYearly: e.target.checked }))
                        }
                        className="rounded border-slate-300 text-brand-violet"
                      />
                      Repeat yearly
                    </label>
                  ) : (
                    <span />
                  )}
                  <Button type="submit" size="sm" icon={Plus}>
                    Add Holiday
                  </Button>
                </div>
              </form>
              <div className="divide-y divide-slate-100">
                {holidays.length === 0 ? (
                  <p className="py-3 text-xs text-slate-400">No holidays added.</p>
                ) : (
                  holidays.map((h) => (
                    <div key={h.id} className="flex items-center justify-between py-2.5 text-sm">
                      <div>
                        <span className="font-semibold text-slate-800">{h.holidayDate}</span>
                        {h.reason && <span className="ml-2 text-xs text-slate-500">{h.reason}</span>}
                        {h.isRecurringYearly && (
                          <span className="ml-2 rounded bg-indigo-50 px-1.5 py-0.5 text-[10px] font-semibold text-brand-indigo">
                            Yearly
                          </span>
                        )}
                      </div>
                      <button
                        type="button"
                        onClick={() => handleDeleteHoliday(h.id)}
                        className="rounded p-1 text-slate-400 hover:bg-rose-50 hover:text-rose-600"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    </div>
                  ))
                )}
              </div>
            </div>
          </div>

          {/* One-off Blocked Times (shop-wide endpoint) */}
          {scope === 'shop' && (
            <div className="card p-5">
              <h2 className="mb-3 text-base font-bold text-slate-900">One-off Blocked Times</h2>
              <form
                onSubmit={handleAddBlocked}
                className="mb-4 grid grid-cols-1 gap-2 sm:grid-cols-12"
              >
                <input
                  type="datetime-local"
                  required
                  value={newBlocked.startTime}
                  onChange={(e) => setNewBlocked((p) => ({ ...p, startTime: e.target.value }))}
                  className="input-field py-2 text-xs sm:col-span-3"
                />
                <input
                  type="datetime-local"
                  required
                  value={newBlocked.endTime}
                  onChange={(e) => setNewBlocked((p) => ({ ...p, endTime: e.target.value }))}
                  className="input-field py-2 text-xs sm:col-span-3"
                />
                <input
                  type="text"
                  placeholder="Reason (e.g. Maintenance)"
                  value={newBlocked.reason}
                  onChange={(e) => setNewBlocked((p) => ({ ...p, reason: e.target.value }))}
                  className="input-field py-2 text-xs sm:col-span-4"
                />
                <Button type="submit" size="sm" icon={Plus} className="sm:col-span-2">
                  Block
                </Button>
              </form>
              <div className="divide-y divide-slate-100">
                {blockedTimes.length === 0 ? (
                  <p className="py-3 text-xs text-slate-400">No one-off blocked periods.</p>
                ) : (
                  blockedTimes.map((bt) => (
                    <div key={bt.id} className="flex items-center justify-between py-2.5 text-sm">
                      <div>
                        <span className="font-medium text-slate-800">
                          {formatDateTime(bt.startTime)} → {formatDateTime(bt.endTime)}
                        </span>
                        {bt.reason && (
                          <span className="ml-2 text-xs text-slate-500">({bt.reason})</span>
                        )}
                      </div>
                      <button
                        type="button"
                        onClick={() => handleDeleteBlocked(bt.id)}
                        className="rounded p-1 text-slate-400 hover:bg-rose-50 hover:text-rose-600"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    </div>
                  ))
                )}
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
