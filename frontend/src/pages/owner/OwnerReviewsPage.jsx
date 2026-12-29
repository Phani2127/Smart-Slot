import React, { useEffect, useState } from 'react';
import { useSelector } from 'react-redux';
import { Link } from 'react-router-dom';
import { MessageSquareText, Send, Store } from 'lucide-react';
import { selectSelectedOwnerShop } from '../../features/shops/shopsSlice';
import { shopApi } from '../../api/shopApi';
import { ownerApi } from '../../api/ownerApi';
import RatingStars from '../../components/common/RatingStars';
import Button from '../../components/common/Button';
import EmptyState from '../../components/common/EmptyState';
import ErrorBanner from '../../components/common/ErrorBanner';
import Spinner from '../../components/common/Spinner';
import { useToast } from '../../components/common/ToastContext';
import { formatDate } from '../../utils/dateTime';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function OwnerReviewsPage() {
  const activeShop = useSelector(selectSelectedOwnerShop);
  const toast = useToast();

  const [reviews, setReviews] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [replyingId, setReplyingId] = useState(null);
  const [replyText, setReplyText] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const loadReviews = () => {
    if (!activeShop?.id) return;
    setLoading(true);
    setError(null);
    shopApi
      .getReviews(activeShop.id, { page: 0, size: 50 })
      .then((data) => setReviews(Array.isArray(data) ? data : data?.content || []))
      .catch((err) => setError(extractErrorMessage(err, 'Failed to load reviews.')))
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    loadReviews();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [activeShop?.id]);

  const handleReplySubmit = async (reviewId) => {
    if (!replyText.trim()) return;
    setSubmitting(true);
    try {
      await ownerApi.replyReview(reviewId, replyText.trim());
      toast.success('Reply posted!');
      setReplyingId(null);
      setReplyText('');
      loadReviews();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Could not post reply.'));
    } finally {
      setSubmitting(false);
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
      <div>
        <h1 className="text-2xl font-extrabold text-slate-900">Customer Reviews</h1>
        <p className="mt-1 text-sm text-slate-500">
          Respond to customer feedback for <span className="font-semibold">{activeShop.name}</span>.
        </p>
      </div>

      <ErrorBanner message={error} onRetry={loadReviews} />

      {loading ? (
        <Spinner label="Loading reviews..." />
      ) : reviews.length === 0 ? (
        <EmptyState
          icon={MessageSquareText}
          title="No reviews yet"
          description="Completed bookings can leave verified reviews here."
        />
      ) : (
        <div className="space-y-4">
          {reviews.map((rev) => (
            <div key={rev.id} className="card p-5">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div>
                  <p className="text-sm font-bold text-slate-900">
                    {rev.customerName || 'Verified Customer'}
                  </p>
                  <p className="text-xs text-slate-400">{formatDate(rev.createdAt)}</p>
                </div>
                <RatingStars rating={rev.rating} />
              </div>

              {rev.comment && <p className="mt-3 text-sm text-slate-700">{rev.comment}</p>}

              {rev.ownerReply && replyingId !== rev.id && (
                <div className="mt-3 rounded-lg border-l-4 border-brand-violet bg-indigo-50/50 p-3">
                  <div className="flex items-center justify-between">
                    <span className="text-xs font-bold text-brand-indigo">Your Reply</span>
                    <button
                      type="button"
                      onClick={() => {
                        setReplyingId(rev.id);
                        setReplyText(rev.ownerReply);
                      }}
                      className="text-xs font-semibold text-brand-violet hover:underline"
                    >
                      Edit
                    </button>
                  </div>
                  <p className="mt-1 text-xs text-slate-700">{rev.ownerReply}</p>
                </div>
              )}

              {replyingId === rev.id ? (
                <div className="mt-4 space-y-2">
                  <textarea
                    rows={3}
                    value={replyText}
                    onChange={(e) => setReplyText(e.target.value)}
                    placeholder="Write a polite, helpful reply..."
                    className="input-field resize-none text-sm"
                  />
                  <div className="flex justify-end gap-2">
                    <Button
                      variant="secondary"
                      size="sm"
                      onClick={() => {
                        setReplyingId(null);
                        setReplyText('');
                      }}
                    >
                      Cancel
                    </Button>
                    <Button
                      size="sm"
                      icon={Send}
                      loading={submitting}
                      onClick={() => handleReplySubmit(rev.id)}
                    >
                      Post Reply
                    </Button>
                  </div>
                </div>
              ) : (
                !rev.ownerReply && (
                  <div className="mt-3">
                    <Button
                      variant="secondary"
                      size="sm"
                      onClick={() => {
                        setReplyingId(rev.id);
                        setReplyText('');
                      }}
                    >
                      Reply to Review
                    </Button>
                  </div>
                )
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
