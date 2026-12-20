const CALL_EVENT_TYPES = new Set([
  'call.queued',
  'call.ringing',
  'call.answered',
  'call.ended',
]);

const AGENT_STATUSES = new Set([
  'available',
  'on_call',
  'break',
  'offline',
]);

const CALL_END_REASONS = new Set(['completed', 'abandoned']);

function isRecord(value) {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function isNonEmptyString(value) {
  return typeof value === 'string' && value.trim().length > 0;
}

function normalizeCallEventData(type, data, errors) {
  if (!isRecord(data)) {
    errors.push('data must be an object');
    return undefined;
  }

  if (type === 'call.queued') {
    const normalized = {};
    for (const field of ['from', 'queue']) {
      if (!isNonEmptyString(data[field])) {
        errors.push(`data.${field} must be a non-empty string`);
      } else {
        normalized[field] = data[field].trim();
      }
    }
    return normalized;
  }

  if (type === 'call.ended') {
    if (!CALL_END_REASONS.has(data.reason)) {
      errors.push('data.reason must be "completed" or "abandoned"');
      return {};
    }
    return { reason: data.reason };
  }

  if (type === 'agent.status_changed') {
    if (!AGENT_STATUSES.has(data.status)) {
      errors.push(
        'data.status must be "available", "on_call", "break", or "offline"',
      );
    }

    if (data.name !== undefined && typeof data.name !== 'string') {
      errors.push('data.name must be a string when provided');
    }

    return {
      ...(AGENT_STATUSES.has(data.status) ? { status: data.status } : {}),
      ...(typeof data.name === 'string' ? { name: data.name } : {}),
    };
  }

  return undefined;
}

/**
 * Validates an already-parsed webhook payload and returns its normalized form.
 * The HTTP layer must verify signatures against the raw request body before parsing.
 */
export function normalizeWebhookEvent(input) {
  const errors = [];
  if (!isRecord(input)) {
    return { ok: false, errors: ['Webhook payload must be a JSON object'] };
  }

  for (const field of ['event_id', 'run_id', 'type']) {
    if (!isNonEmptyString(input[field])) {
      errors.push(`${field} must be a non-empty string`);
    }
  }

  const occurredAtMs =
    typeof input.occurred_at === 'string'
      ? Date.parse(input.occurred_at)
      : Number.NaN;
  if (!Number.isFinite(occurredAtMs)) {
    errors.push('occurred_at must be a parseable date string');
  }

  if (errors.length > 0) {
    return { ok: false, errors };
  }

  const type = input.type.trim();
  const supported =
    CALL_EVENT_TYPES.has(type) || type === 'agent.status_changed';

  const event = {
    eventId: input.event_id.trim(),
    runId: input.run_id.trim(),
    type,
    occurredAt: new Date(occurredAtMs).toISOString(),
    supported,
  };

  if (!supported) {
    return { ok: true, event };
  }

  if (type === 'call.queued' || type === 'call.ringing' ||
      type === 'call.answered' || type === 'call.ended') {
    if (!isNonEmptyString(input.call_id)) {
      errors.push('call_id must be a non-empty string');
    } else {
      event.callId = input.call_id.trim();
    }
  }

  if (type === 'call.ringing' || type === 'call.answered' ||
      type === 'agent.status_changed') {
    if (!isNonEmptyString(input.agent_id)) {
      errors.push('agent_id must be a non-empty string');
    } else {
      event.agentId = input.agent_id.trim();
    }
  }

  if (
    type === 'call.queued' ||
    type === 'call.ended' ||
    type === 'agent.status_changed'
  ) {
    const data = normalizeCallEventData(type, input.data, errors);
    if (data !== undefined) event.data = data;
  }

  if (errors.length > 0) {
    return { ok: false, errors };
  }

  return { ok: true, event };
}
