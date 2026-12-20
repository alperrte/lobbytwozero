import { emailPattern, hasRequiredPasswordComposition, registerLimits } from "./register.schema";

/**
 * Şifremi unuttum / şifre sıfırlama formları (kaynak: `POST /password/forgot`, `POST /password/reset`). Hata MESAJI değil
 * KOD döner; metin `Auth.fields.<alan>.<kod>` anahtarından gelir. Parola kırpılmaz ve hiçbir yerde saklanmaz; gücünü
 * yalnız sunucu belirler (`WEAK_PASSWORD`).
 */
export type ForgotErrors = { email?: "required" | "invalid" | "tooLong" };

/** Şifremi unuttum e-postasını doğrular: boş, çok uzun ya da biçimsiz adres hata döner. */
export function validateForgotPassword(rawEmail: string): ForgotErrors {
  const email = rawEmail.trim();
  if (email === "") {
    return { email: "required" };
  }
  if (email.length > registerLimits.emailMax) {
    return { email: "tooLong" };
  }
  return emailPattern.test(email) ? {} : { email: "invalid" };
}

/** Hata olduğunda odaklanılacak alan sırası. */
export const resetFieldOrder = ["newPassword", "confirmation"] as const;
/** Yeni parola formu alan adları. */
export type ResetField = (typeof resetFieldOrder)[number];

/** Yeni parola ve tekrarı. */
export type ResetValues = { newPassword: string; confirmation: string };
/** Boş yeni parola formu. */
export const emptyResetValues: ResetValues = { newPassword: "", confirmation: "" };

/** Alan bazında doğrulama hataları. */
export type ResetErrors = {
  newPassword?: "required" | "tooShort" | "tooLong" | "composition";
  confirmation?: "required" | "mismatch";
};

/** Yeni parolayı kayıttaki parola kurallarıyla doğrular ve tekrarın eşleştiğini denetler. */
export function validateReset(values: ResetValues): ResetErrors {
  const errors: ResetErrors = {};

  if (values.newPassword === "") {
    errors.newPassword = "required";
  } else if (values.newPassword.length < registerLimits.passwordMin) {
    errors.newPassword = "tooShort";
  } else if (values.newPassword.length > registerLimits.passwordMax) {
    errors.newPassword = "tooLong";
  } else if (!hasRequiredPasswordComposition(values.newPassword)) {
    errors.newPassword = "composition";
  }

  if (values.confirmation === "") {
    errors.confirmation = "required";
  } else if (values.confirmation !== values.newPassword) {
    errors.confirmation = "mismatch";
  }

  return errors;
}

/** Odaklanılacak ilk hatalı alanı döner; hata yoksa `null`. */
export function firstInvalidResetField(errors: ResetErrors): ResetField | null {
  return resetFieldOrder.find((field) => errors[field] !== undefined) ?? null;
}
