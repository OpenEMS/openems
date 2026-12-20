import { TranslateService } from "@ngx-translate/core";
import { Language } from "src/app/shared/type/language";
import cz from "./cz.json";
import de from "./de.json";
import en from "./en.json";
import es from "./es.json";
import fr from "./fr.json";
import ja from "./ja.json";
import lt from "./lt.json";
import nl from "./nl.json";
import sv from "./sv.json";

export async function loadStorageTranslations(translate: TranslateService): Promise<void> {
    const translations = await Language.normalizeAdditionalTranslationFiles({
        cs: cz,
        de,
        en,
        es,
        fr,
        ja,
        lt,
        nl,
        sv,
    });
    for (const { lang, translation, shouldMerge } of translations) {
        translate.setTranslation(lang, translation, shouldMerge);
    }
}
