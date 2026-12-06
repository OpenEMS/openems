import { ChangeDetectionStrategy, Component, Input, model } from "@angular/core";
import { FormsModule, ReactiveFormsModule } from "@angular/forms";
import { TranslateService } from "@ngx-translate/core";
import { NgxSpinnerModule } from "ngx-spinner";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { Language } from "src/app/shared/type/language";
import cz from "../i18n/cz.json";
import de from "../i18n/de.json";
import en from "../i18n/en.json";
import es from "../i18n/es.json";
import fr from "../i18n/fr.json";
import ja from "../i18n/ja.json";
import lt from "../i18n/lt.json";
import nl from "../i18n/nl.json";
import sv from "../i18n/sv.json";
import { JsCalendar } from "../js-calendar-task";
import { TaskFormMonthlyComponent } from "./monthly/monthly";
import { TaskFormTimePickerComponent } from "./timepicker/timepicker";
import { TaskFormWeeklyComponent } from "./weekly/weekly";

@Component({
    selector: "oe-schedule-task-form",
    templateUrl: "./task-form.component.html",
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [
        CommonUiModule,
        NgxSpinnerModule,
        FormsModule,
        ReactiveFormsModule,
        TaskFormMonthlyComponent,
        TaskFormWeeklyComponent,
        TaskFormTimePickerComponent,
    ],
})
export class TaskFormComponent {
    @Input() public allowedPeriods?: JsCalendar.Types.RecurrenceRule["frequency"][];

    public startTime = model.required<string | null>();
    public endTime = model.required<string | null>();
    public payload = model.required<JsCalendar.OpenEMSPayload<unknown>>();
    public recurrenceRuleByDay = model.required<JsCalendar.Types.RecurrenceRule | null>();

    constructor(private translate: TranslateService) {
        Language.normalizeAdditionalTranslationFiles({
            cs: cz,
            de: de,
            en: en,
            es: es,
            fr: fr,
            ja: ja,
            lt: lt,
            nl: nl,
            sv: sv,
        }).then((translations) => {
            for (const { lang, translation, shouldMerge } of translations) {
                translate.setTranslation(lang, translation, shouldMerge);
            }
        });
    }

    protected setRecurrenceRuleByDay(event: CustomEvent) {
        this.recurrenceRuleByDay.update((_el) => {
            return { frequency: event.detail.value };
        });
    }
}
