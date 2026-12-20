/**
 * İki adımlı doğrulama kod biçimleri. Giriş, hesap silme ve hesap güvenliği formları aynı kuralı buradan okur;
 * asıl doğrulamayı sunucu yapar, buradaki denetim yalnız gereksiz isteği önler.
 */

/** Kimlik doğrulayıcı uygulamanın ürettiği TOTP kodunun hane sayısı. */
export const totpCodeLength = 6;

/** Kurtarma kodu uzunluğu: `XXXXX-XXXXX` (5 karakter + tire + 5 karakter). */
export const recoveryCodeLength = 11;

/** TOTP kodu: tam 6 rakam (baştaki 0 korunur, sayıya çevrilmez). */
export const totpPattern = /^[0-9]{6}$/;

/** Kurtarma kodu: tire ile ayrılmış iki adet 5 karakterlik harf/rakam grubu. */
export const recoveryCodePattern = /^[A-Za-z0-9]{5}-[A-Za-z0-9]{5}$/;
