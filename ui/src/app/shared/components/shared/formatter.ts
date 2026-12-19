import { formatNumber } from "@angular/common";
import { Currency } from "../../shared";
import { Language } from "../../type/language";

export namespace Formatter {
    // Changes the number format based on the language selected.
    /* eslint-disable no-restricted-syntax */
    let locale: string = Language.geti18nLocale();

    /** @internal Only for testing */
    export function setLocale(lang: string): void {
        locale = lang;
    }

    export const FORMAT_WATT = (value: number) => {
        return formatNumber(value, locale, "1.0-0") + " W";
    };
    export const FORMAT_VOLT_AMPERE = (value: number) => {
        return formatNumber(value, locale, "1.0-0") + " VA";
    };

    export const FORMAT_VOLT_AMPERE_REACTIVE = (value: number) => {
        return formatNumber(value, locale, "1.0-0") + " var";
    };

    export const FORMAT_KILO_VOLT_AMPERE_REACTIVE = (value: number) => {
        return formatNumber(value, locale, "1.0-0") + " kvar";
    };

    export const FORMAT_KILO_WATT = (value: number) => {
        return formatNumber(value, locale, "1.0-2") + " kW";
    };

    export const FORMAT_WATT_HOURS = (value: number) => {
        return formatNumber(value, locale, "1.0-0") + " Wh";
    };

    export const FORMAT_KILO_WATT_HOURS = (value: number, digitsInfo: string = "1.0-0") => {
        return formatNumber(value, locale, digitsInfo) + " kWh";
    };

    export const FORMAT_VOLT = (value: number) => {
        return formatNumber(value, locale, "1.0-0") + " V";
    };

    export const FORMAT_AMPERE = (value: number) => {
        return formatNumber(value, locale, "1.1-1") + " A";
    };

    export const FORMAT_CELSIUS = (value: number) => {
        return formatNumber(value, locale, "1.0-0") + " °C";
    };

    export const FORMAT_PERCENT = (value: number) => {
        return formatNumber(value, locale, "1.0-0") + " %";
    };

    export const FORMAT_BAR = (value: number) => {
        return formatNumber(value, locale, "1.1-1") + " mbar";
    };

    export const FORMAT_HOUR = (value: number) => {
        return formatNumber(value, locale, "1.0-0") + " h";
    };

    export const FORMAT_CURRENCY_PER_KWH = (value: number | string, currency: Currency.Code | null = "EUR") => {
        return (
            formatNumber(Number.parseInt(value.toString()), locale, "1.0-2") +
            " " +
            Currency.getCurrencyLabelByCurrency(currency)
        );
    };

    export const formatSafely = (value: number | string | null, format: string) => {
        if (value == null) {
            return value;
        }

        return formatNumber(parseFloat(value.toString()), locale, format);
    };

    export const formatSafelyWithSuffix = (value: number | string | null, format: string, suffix: string | null) => {
        const formattedValue = Formatter.formatSafely(value, format);
        if (formattedValue == null) {
            return null;
        }
        return formattedValue + " " + suffix;
    };

    export const formatSignedValue = (
        value: number | null | undefined,
        options: { unit: string; locale: string; digitsInfo?: string; label?: string },
    ): string | undefined => {
        if (value == null) {
            return undefined;
        }
        const formattedValue = formatNumber(value, options.locale, options.digitsInfo ?? "1.0-0");
        return `${value >= 0 ? "+ " : ""}${formattedValue} ${options.unit}${options.label ? " " + options.label : ""}`;
    };
}
