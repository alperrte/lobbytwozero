/**
 * Giriş formu: sınırlar ve elle yazılmış doğrulama (ek bağımlılık yok). Hata MESAJI değil hata KODU döner;
 * metin `Auth.fields.<alan>.<kod>` i18n anahtarından gelir. Parola kırpılmaz ve hiçbir yerde saklanmaz.
 */
export const loginLimits = { identifierMax: 254, passwordMax: 128 } as const;

/** Hata olduğunda odaklanılacak alan sırası (ekrandaki sırayla aynı). */
export const loginFieldOrder = ["identifier", "password"] as const;
/** Giriş formu alan adları. */
export type LoginField = (typeof loginFieldOrder)[number];

/** Giriş formu değerleri; kimlik e-posta ya da kullanıcı adı olabilir. */
export type LoginValues = { identifier: string; password: string };
/** Boş giriş formu. */
export const emptyLoginValues: LoginValues = { identifier: "", password: "" };

/** Alan bazında doğrulama hataları; hatasız alan yer almaz. */
export type LoginErrors = {
  identifier?: "required" | "tooLong";
  password?: "required" | "tooLong";
};

/** Giriş formunu istemcide doğrular: boş ve çok uzun değerleri yakalar. Parola biçimi burada denetlenmez. */
export function validateLogin(values: LoginValues): LoginErrors {
  const errors: LoginErrors = {};
  const identifier = values.identifier.trim();
  if (identifier === "") {
    errors.identifier = "required";
  } else if (identifier.length > loginLimits.identifierMax) {
    errors.identifier = "tooLong";
  }
  if (values.password === "") {
    errors.password = "required";
  } else if (values.password.length > loginLimits.passwordMax) {
    errors.password = "tooLong";
  }
  return errors;
}

/** Hatalı alanlardan formdaki sıraya göre ilkini verir (odak için). */
export function firstInvalidLoginField(errors: LoginErrors): LoginField | null {
  return loginFieldOrder.find((field) => errors[field] !== undefined) ?? null;
}
