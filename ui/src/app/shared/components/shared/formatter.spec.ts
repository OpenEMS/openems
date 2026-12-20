import { registerLocaleData } from "@angular/common";
import localeDe from "@angular/common/locales/de";
import { Formatter } from "./formatter";

describe("Formatter.formatSignedValue", () => {
    beforeAll(() => registerLocaleData(localeDe));

    it("omits missing values", () => {
        expect(Formatter.formatSignedValue(null, { unit: "kWh", locale: "en" })).toBeUndefined();
        expect(Formatter.formatSignedValue(undefined, { unit: "kWh", locale: "en" })).toBeUndefined();
    });

    it("includes a plus sign for zero and positive energy values", () => {
        expect(Formatter.formatSignedValue(0, { unit: "kWh", locale: "en" })).toBe("+ 0 kWh");
        expect(Formatter.formatSignedValue(5.4, { unit: "kWh", locale: "en" })).toBe("+ 5 kWh");
    });

    it("appends a supplied label", () => {
        expect(Formatter.formatSignedValue(5, { unit: "kWh", locale: "de", label: "noch erwartet" })).toBe(
            "+ 5 kWh noch erwartet",
        );
    });

    it("formats monetary values using the requested language and precision", () => {
        expect(Formatter.formatSignedValue(0.5, { unit: "EUR", locale: "de", digitsInfo: "1.2-2" })).toBe("+ 0,50 EUR");
        expect(Formatter.formatSignedValue(0.5, { unit: "EUR", locale: "en", digitsInfo: "1.2-2" })).toBe("+ 0.50 EUR");
    });

    it("keeps negative values without adding a plus sign", () => {
        expect(Formatter.formatSignedValue(-0.25, { unit: "EUR", locale: "de", digitsInfo: "1.2-2" })).toBe(
            "-0,25 EUR",
        );
    });
});
