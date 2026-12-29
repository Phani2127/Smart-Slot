export function extractErrorMessage(err, fallback = 'Something went wrong. Please try again.') {
  if (!err) return fallback;
  if (typeof err === 'string') return err;
  const data = err.response?.data;
  if (data) {
    if (data.fieldErrors && Object.keys(data.fieldErrors).length > 0) {
      const firstFieldErr = Object.values(data.fieldErrors)[0];
      if (firstFieldErr) return String(firstFieldErr);
    }
    if (data.message) return data.message;
    if (data.error) return data.error;
  }
  if (err.message === 'Network Error') {
    return 'Unable to reach the server. Please check that the SmartSlot backend is running.';
  }
  return err.message || fallback;
}

export function extractFieldErrors(err) {
  const fieldErrors = err?.response?.data?.fieldErrors;
  if (fieldErrors && typeof fieldErrors === 'object') {
    return fieldErrors;
  }
  return {};
}
