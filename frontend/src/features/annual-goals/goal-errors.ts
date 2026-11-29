import { getErrorMessage, isApiError } from '../../shared/helpers/problem-details.helpers';

/** Preserve contract validation messages as well as normalized API Problem Details. */
export function goalError(error: unknown): string {
  return isApiError(error) ? getErrorMessage(error) : error instanceof Error ? error.message : getErrorMessage(error);
}
