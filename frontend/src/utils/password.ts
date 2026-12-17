/** Must match the backend rules in PasswordRules (length 8-72, upper, lower, digit, symbol). */
const COMPLEXITY = /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9]).+$/;

export const PASSWORD_HINT =
  "At least 8 characters with an uppercase letter, a lowercase letter, a number and a symbol.";

export function isAcceptablePassword(value: string): boolean {
  return value.length >= 8 && value.length <= 72 && COMPLEXITY.test(value);
}
