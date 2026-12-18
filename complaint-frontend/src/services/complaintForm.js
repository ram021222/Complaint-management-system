export const COMPLAINT_CATEGORIES = [
  "Internet / Wi-Fi",
  "Electricity",
  "Water Supply",
  "Hostel / Accommodation",
  "Food / Canteen",
  "Classroom / Infrastructure",
  "Transport",
  "Fees / Accounts",
  "Academic / Faculty",
  "Maintenance",
  "Security",
  "Other"
];

export function buildComplaintPayload(fields, category, customCategory = "") {
  const { customCategory: ignored, ...payload } = fields;
  return {
    ...payload,
    category: category === "__CUSTOM__" ? customCategory.trim() : category
  };
}

export function isStrongPassword(password) {
  return password.length >= 8
    && password.length <= 72
    && isBcryptCompatiblePassword(password)
    && /[A-Za-z]/.test(password)
    && /[0-9]/.test(password)
    && /[^A-Za-z0-9\s]/.test(password);
}

export function isBcryptCompatiblePassword(password) {
  return new TextEncoder().encode(password).length <= 72;
}

export function authenticationErrorMessage(error) {
  if (error.status === 401) return "Email or password is incorrect.";
  if (error.status) return error.message;
  return "Unable to connect right now. Check your connection and try again.";
}
