import { describe, expect, it } from "vitest";
import { globalErrorLocale, globalErrorMessages } from "./global-error-messages";
import en from "./messages/en.json";
import tr from "./messages/tr.json";

describe("kök hata sayfası metinleri", () => {
  it.each([
    ["tr", tr],
    ["en", en]
  ] as const)("%s metinleri çeviri dosyasıyla aynıdır", (locale, messages) => {
    expect(globalErrorMessages[locale]).toEqual({
      title: messages.Errors.title,
      description: messages.Errors.description,
      retry: messages.Errors.retry,
      home: messages.NotFound.backHome,
      reference: messages.Errors.reference
    });
  });

  it.each([
    ["/en/profile", "en"],
    ["/tr/profil", "tr"],
    ["/", "tr"],
    ["/english", "tr"],
    [null, "tr"]
  ] as const)("%s adresinin dili %s", (pathname, locale) => {
    expect(globalErrorLocale(pathname)).toBe(locale);
  });
});
