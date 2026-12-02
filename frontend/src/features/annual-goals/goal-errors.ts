import { getErrorMessage, isApiError } from '../../shared/helpers/problem-details.helpers';

/** Preserve contract validation messages as well as normalized API Problem Details. */
export function goalError(error: unknown): string {
  const message = isApiError(error) ? getErrorMessage(error) : error instanceof Error ? error.message : getErrorMessage(error);
  return message.replace(/\s*(?:conforme a\s+)?HU-14\.?/g, '').replace(/SR-17/g, '').trim();
}
