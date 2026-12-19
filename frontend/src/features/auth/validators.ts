export interface ValidationErrors {
  fullName?: string;
  email?: string;
  password?: string;
  confirmPassword?: string;
}

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const PASSWORD_COMPLEXITY_PATTERN = /^(?=.*[A-Za-z])(?=.*\d).+$/;

export function validateLoginForm(email: string, password: string): ValidationErrors {
  const errors: ValidationErrors = {};
  const trimmedEmail = email.trim();

  if (!trimmedEmail) {
    errors.email = "Email is required.";
  } else if (!EMAIL_PATTERN.test(trimmedEmail)) {
    errors.email = "Enter a valid email address.";
  }

  if (!password) {
    errors.password = "Password is required.";
  }

  return errors;
}

export function validateRegisterForm(
  fullName: string,
  email: string,
  password: string,
  confirmPassword: string,
): ValidationErrors {
  const errors = validateLoginForm(email, password);
  const trimmedName = fullName.trim();

  if (!trimmedName) {
    errors.fullName = "Full name is required.";
  } else if (trimmedName.length < 2 || trimmedName.length > 200) {
    errors.fullName = "Full name must be between 2 and 200 characters.";
  }

  if (!errors.password) {
    if (password.length < 8 || password.length > 128) {
      errors.password = "Password must be between 8 and 128 characters.";
    } else if (!PASSWORD_COMPLEXITY_PATTERN.test(password)) {
      errors.password = "Password must contain at least one letter and one number.";
    }
  }

  if (confirmPassword !== password) {
    errors.confirmPassword = "Passwords do not match.";
  }

  return errors;
}

export function sanitizeNextPath(nextParam: string | null): string {
  if (!nextParam) {
    return "/dashboard";
  }
  if (!nextParam.startsWith("/") || nextParam.startsWith("//")) {
    return "/dashboard";
  }
  return nextParam;
}
