import { apiRequest, requireIfMatch } from './client.js';

export function listHolidays({ fromDate, toDate, page = 0, pageSize = 25, signal } = {}) {
  return apiRequest('/holidays', {
    method: 'GET',
    query: { fromDate, toDate, page, pageSize },
    signal,
  });
}

export function listRecurringHolidays({ fromDate, toDate, signal } = {}) {
  return apiRequest('/holidays/recurring', {
    method: 'GET',
    query: { fromDate, toDate },
    signal,
  });
}

export function getHoliday(holidayId, { signal } = {}) {
  return apiRequest(`/holidays/${encodeURIComponent(holidayId)}`, {
    method: 'GET',
    signal,
  });
}

export function createHoliday(input) {
  return apiRequest('/holidays', {
    method: 'POST',
    body: input,
  });
}

export function updateHoliday(holidayId, input, ifMatch) {
  return apiRequest(`/holidays/${encodeURIComponent(holidayId)}`, {
    method: 'PATCH',
    body: input,
    ifMatch: requireIfMatch(ifMatch),
  });
}

export function previewHolidayImport(csvContent) {
  return apiRequest('/holidays/import/preview', {
    method: 'POST',
    body: { csvContent },
    timeoutMs: 120000,
  });
}

export function commitHolidayImport(csvContent, duplicateMode = 'SKIP') {
  return apiRequest('/holidays/import/commit', {
    method: 'POST',
    body: { csvContent, duplicateMode },
    timeoutMs: 120000,
  });
}
