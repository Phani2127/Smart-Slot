export const APPOINTMENT_STATUS_STYLES = {
  CONFIRMED: {
    label: 'Confirmed',
    className: 'bg-teal-50 text-teal-700 border-teal-200',
    dot: 'bg-brand-teal',
  },
  COMPLETED: {
    label: 'Completed',
    className: 'bg-indigo-50 text-indigo-700 border-indigo-200',
    dot: 'bg-brand-violet',
  },
  CANCELLED: {
    label: 'Cancelled',
    className: 'bg-slate-100 text-slate-600 border-slate-200',
    dot: 'bg-slate-400',
  },
  NO_SHOW: {
    label: 'No Show',
    className: 'bg-orange-50 text-orange-700 border-orange-200',
    dot: 'bg-brand-coral',
  },
};

export const APPROVAL_STATUS_STYLES = {
  PENDING: {
    label: 'Pending Approval',
    className: 'bg-amber-50 text-amber-700 border-amber-200',
  },
  APPROVED: {
    label: 'Approved',
    className: 'bg-teal-50 text-teal-700 border-teal-200',
  },
  REJECTED: {
    label: 'Rejected',
    className: 'bg-rose-50 text-rose-700 border-rose-200',
  },
};

export const COMPLAINT_STATUS_STYLES = {
  OPEN: {
    label: 'Open',
    className: 'bg-orange-50 text-orange-700 border-orange-200',
  },
  UNDER_REVIEW: {
    label: 'Under Review',
    className: 'bg-indigo-50 text-indigo-700 border-indigo-200',
  },
  RESOLVED: {
    label: 'Resolved',
    className: 'bg-teal-50 text-teal-700 border-teal-200',
  },
  DISMISSED: {
    label: 'Dismissed',
    className: 'bg-slate-100 text-slate-600 border-slate-200',
  },
};

export const ROLE_STYLES = {
  CUSTOMER: {
    label: 'Customer',
    className: 'bg-slate-100 text-slate-700 border-slate-200',
  },
  SHOP_OWNER: {
    label: 'Shop Owner',
    className: 'bg-indigo-50 text-brand-indigo border-indigo-200',
  },
  ADMIN: {
    label: 'Admin',
    className: 'bg-violet-50 text-brand-violet border-violet-200',
  },
};

export function getAppointmentStatus(status) {
  return APPOINTMENT_STATUS_STYLES[status] || {
    label: status || 'Unknown',
    className: 'bg-slate-100 text-slate-600 border-slate-200',
    dot: 'bg-slate-400',
  };
}

export function getApprovalStatus(status) {
  return APPROVAL_STATUS_STYLES[status] || {
    label: status || 'Unknown',
    className: 'bg-slate-100 text-slate-600 border-slate-200',
  };
}

export function getComplaintStatus(status) {
  return COMPLAINT_STATUS_STYLES[status] || {
    label: status || 'Unknown',
    className: 'bg-slate-100 text-slate-600 border-slate-200',
  };
}

export function getRoleStyle(role) {
  return ROLE_STYLES[role] || {
    label: role || 'User',
    className: 'bg-slate-100 text-slate-600 border-slate-200',
  };
}

export const COMPLAINT_CATEGORIES = [
  { value: 'NO_SHOW_BY_SHOP', label: 'No Show by Shop' },
  { value: 'OVERCHARGING', label: 'Overcharging' },
  { value: 'HYGIENE', label: 'Hygiene Issue' },
  { value: 'MISBEHAVIOR', label: 'Staff Misbehavior' },
  { value: 'FRAUD', label: 'Suspected Fraud' },
  { value: 'OTHER', label: 'Other' },
];
