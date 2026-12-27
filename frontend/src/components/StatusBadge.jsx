import React from 'react';
import { humanize } from '../utils/format';

const COLOR_MAP = {
  // Ticket Status
  OPEN: 'blue',
  IN_PROGRESS: 'sky',
  PENDING: 'amber',
  RESOLVED: 'green',
  CLOSED: 'gray',

  // Priority / Risk
  CRITICAL: 'red',
  HIGH: 'amber',
  MEDIUM: 'blue',
  LOW: 'gray',

  // Assets
  ASSIGNED: 'blue',
  IN_STOCK: 'green',
  MAINTENANCE: 'amber',
  RETIRED: 'gray',
  ACTIVE: 'green',
  RETURNED: 'gray',

  // Employment
  ON_LEAVE: 'amber',
  TERMINATED: 'red',

  // Technician Availability
  AVAILABLE: 'green',
  BUSY: 'amber',
  OFFLINE: 'gray',

  // Changes
  DRAFT: 'gray',
  PENDING_APPROVAL: 'amber',
  APPROVED: 'green',
  REJECTED: 'red',
  IMPLEMENTED: 'purple',
  ROLLED_BACK: 'red',

  // Roles
  ADMIN: 'purple',
  TECHNICIAN: 'blue',
  EMPLOYEE: 'gray',

  // KB
  PUBLISHED: 'green',
  ARCHIVED: 'gray',

  // Ticket Types
  INCIDENT: 'red',
  SERVICE_REQUEST: 'sky',
  PROBLEM: 'purple',

  // Notifications
  TICKET_CREATED: 'blue',
  TICKET_ASSIGNED: 'sky',
  TICKET_STATUS_UPDATED: 'amber',
  TICKET_RESOLVED: 'green',
  ASSET_ASSIGNED: 'purple',
  SYSTEM: 'gray',
};

export function StatusBadge({ value, label }) {
  const key = String(value || '').toUpperCase();
  const tone = COLOR_MAP[key] || 'gray';
  return <span className={`badge ${tone}`}>{label || humanize(value)}</span>;
}
