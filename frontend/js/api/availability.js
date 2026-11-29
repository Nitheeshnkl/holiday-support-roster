import { apiRequest, requireIfMatch } from './client.js';

export function listAvailability({ employeeId, fromDate, toDate, page = 0, pageSize = 25, signal } = {}) {
  return apiRequest('/availability', {
    method: 'GET',
    query: { employeeId, fromDate, toDate, page, pageSize },
    signal,
  });
}

export function createAvailability(input) {
  return apiRequest('/availability', {
    method: 'POST',
    body: input,
  });
}

export function updateAvailability(availabilityId, input, ifMatch) {
  return apiRequest(`/availability/${encodeURIComponent(availabilityId)}`, {
    method: 'PATCH',
    body: input,
    ifMatch: requireIfMatch(ifMatch),
  });
}

export function withdrawAvailability(availabilityId, ifMatch) {
  return apiRequest(`/availability/${encodeURIComponent(availabilityId)}/withdraw`, {
    method: 'POST',
    ifMatch: requireIfMatch(ifMatch),
  });
}

export function listAvailabilityOnBehalfGrants({ signal } = {}) {
  return apiRequest('/availability/on-behalf-grants', {
    method: 'GET',
    signal,
  });
}

export function createAvailabilityOnBehalfGrant(input) {
  return apiRequest('/availability/on-behalf-grants', {
    method: 'POST',
    body: input,
  });
}

export function revokeAvailabilityOnBehalfGrant(grantId, input, ifMatch) {
  return apiRequest(`/availability/on-behalf-grants/${encodeURIComponent(grantId)}/revoke`, {
    method: 'POST',
    body: input,
    ifMatch: requireIfMatch(ifMatch),
  });
}

