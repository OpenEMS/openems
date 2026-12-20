import localCS from "@angular/common/locales/cs";
import localDE from "@angular/common/locales/de";
import localEN from "@angular/common/locales/en";
import localES from "@angular/common/locales/es";
import localFR from "@angular/common/locales/fr";
import localJA from "@angular/common/locales/ja";
import localLT from "@angular/common/locales/lt";
import localNL from "@angular/common/locales/nl";
import localSV from "@angular/common/locales/sv";
import { TranslateLoader } from "@ngx-translate/core";
import { Locale } from "date-fns";
import { cs as dateFnsLocaleCs, de as dateFnsLocaleDe, enUS as dateFnsLocaleEn, es as dateFnsLocaleEs, fr as dateFnsLocaleFr, ja as dateFnsLocaleJa, lt as dateFnsLocaleLt, nl as dateFnsLocaleNl, sv as dateFnsLocaleSv, } from "date-fns/locale";
import { Observable, of } from "rxjs";
import cs from "src/assets/i18n/cs.json";
import de from "src/assets/i18n/de.json";

import en from "src/assets/i18n/en.json";
import es from "src/assets/i18n/es.json";
import fr from "src/assets/i18n/fr.json";
import ja from "src/assets/i18n/ja.json";
import lt from "src/assets/i18n/lt.json";
import nl from "src/assets/i18n/nl.json";
import sv from "src/assets/i18n/sv.json";

export interface Translation {
    [key: string]: string | Translation;
}

export class MyTranslateLoader implements TranslateLoader {
    public getTranslation(key: string): Observable<Translation> {
        const language = Language.getByKey(key);
        if (language) {
            return of(language.json);
        }
        return of(Language.DEFAULT.json);
    }
}
export type LanguageKeyUnion = (typeof Language.ALL)[number]["key"];

export class Language {
    public static readonly DE: Language = new Language("German", "de", "de", de, localDE, dateFnsLocaleDe);
    public static readonly EN: Language = new Language("English", "en", "en", en, localEN, dateFnsLocaleEn);
    public static readonly CS: Language = new Language(
        "Czech",
        "cs",
        "de",
        cs,
        localCS /* NOTE: there is no locale in @angular/common for Czech */,
        dateFnsLocaleCs,
    );
    public static readonly NL: Language = new Language("Dutch", "nl", "nl", nl, localNL, dateFnsLocaleNl);
    public static readonly ES: Language = new Language("Spanish", "es", "es", es, localES, dateFnsLocaleEs);
    public static readonly FR: Language = new Language("French", "fr", "fr", fr, localFR, dateFnsLocaleFr);
    public static readonly JA: Language = new Language("Japanese", "ja", "ja", ja, localJA, dateFnsLocaleJa);
    public static readonly LT: Language = new Language("Lithuanian", "lt", "lt", lt, localLT, dateFnsLocaleLt);
    public static readonly SV: Language = new Language("Swedish", "sv", "sv", sv, localSV, dateFnsLocaleSv);

    public static readonly ALL = [
        Language.DE,
        Language.EN,
        Language.CS,
        Language.NL,
        Language.ES,
        Language.FR,
        Language.JA,
        Language.LT,
        Language.SV,
    ];
    public static readonly DEFAULT = Language.EN;

    constructor(
        public readonly title: string,
        public readonly key: string,
        /** The i18n locale key used for translations, */
        public readonly i18nLocaleKey: string,
        public readonly json: any,
        // Angular is not providing common type for locale.
        // https://github.com/angular/angular/issues/30506

        public readonly locale: any,
        public readonly dateFnsLocale: Locale,
    ) {}

    public static get SYSTEM(): Language | null {
        // navigator.userLanguage is a non-standard property (IE) and not defined
        // in the TypeScript DOM lib. Cast to any to silence the compiler.
        const browserLang = navigator.language || (navigator as any).userLanguage;
        return Language.getByBrowserLang(browserLang);
    }

    public static get LOCAL_STORAGE(): Language | null {
        return Language.getByKey(localStorage.LANGUAGE);
    }

    public static getByKey(key: string | null | undefined): Language | null {
        if (key == null) {
            return null;
        }
        for (const language of Language.ALL) {
            if (language.key == key) {
                return language;
            }
        }
        return null;
    }

    public static getByBrowserLang(browserLang: string | null | undefined): Language | null {
        switch (browserLang) {
            case "de":
                return Language.DE;
            case "en":
            case "en-US":
                return Language.EN;
            case "es":
                return Language.ES;
            case "nl":
                return Language.NL;
            case "cs":
                return Language.CS;
            case "fr":
                return Language.FR;
            case "ja":
                return Language.JA;
            case "lt":
                return Language.LT;
            case "sv":
                return Language.SV;
            default:
                return null;
        }
    }

    public static getLocale(language: string) {
        switch (language) {
            case Language.DE.key:
                return Language.DE.locale;
            case Language.EN.key:
                return Language.EN.locale;
            case Language.ES.key:
                return Language.ES.locale;
            case Language.NL.key:
                return Language.NL.locale;
            case Language.CS.key:
                return Language.CS.locale;
            case Language.FR.key:
                return Language.FR.locale;
            case Language.JA.key:
                return Language.JA.locale;
            case Language.LT.key:
                return Language.LT.locale;
            case Language.SV.key:
                return Language.SV.locale;
            default:
                return Language.DEFAULT.locale;
        }
    }

    /**
     * Gets the i18n locale with passed key
     *
     * @param language The language
     * @returns The i18n locale
     */
    public static geti18nLocaleByKey(language: string | null | undefined) {
        const lang = this.getByBrowserLang(language?.toLowerCase());

        if (!lang) {
            console.warn(`Key ${language} not part of ${Language.ALL.map((lang) => lang.title + ":" + lang.key)}`);
        }

        return lang?.i18nLocaleKey ?? Language.DEFAULT.i18nLocaleKey;
    }

    /**
     * Gets the i18n locale key without passed key
     *
     * @returns The i18n locale key
     */
    public static geti18nLocale() {
        return Language.getCurrentLanguage().i18nLocaleKey;
    }

    /**
     * Sets a additional translation file
     *
     * E.g. AdvertismentModule
     *
     * IMPORTANT: Translation keys will overwrite each other. Make sure to use a unique top level key.
     *
     * @param translations The translation files
     * @returns Translations params
     */
    public static async normalizeAdditionalTranslationFiles(
        translations: Partial<Record<LanguageKeyUnion, Translation>>,
    ): Promise<{ lang: LanguageKeyUnion; translation: Translation; shouldMerge: boolean }[]> {
        return Object.entries(translations).map(([lang, translation]) => ({
            lang: lang as LanguageKeyUnion,
            translation,
            shouldMerge: true,
        }));
    }

    /**
     * Gets the i18n locale key without passed key
     *
     * @returns The i18n locale key
     */
    public static getCurrentLanguage(): Language {
        return Language.LOCAL_STORAGE ?? Language.SYSTEM ?? Language.DEFAULT;
    }

    /**
     * Gets the documentation language for the given language key.
     *
     * Only German and English documentation is available, falls back to English otherwise.
     *
     * @param key The language key
     * @returns {@link Language.DE.key} Or {@link Language.EN.key}
     */
    public static getDocsLang(key: string): typeof Language.DE.key | typeof Language.EN.key {
        return key === Language.DE.key ? Language.DE.key : Language.EN.key;
    }
}
