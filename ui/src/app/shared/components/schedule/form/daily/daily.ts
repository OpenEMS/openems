import { ChangeDetectionStrategy, Component, model, ModelSignal } from "@angular/core";
import { ReactiveFormsModule } from "@angular/forms";
import { TranslateService } from "@ngx-translate/core";
import { NgxSpinnerModule } from "ngx-spinner";
import { v4 as uuidv4 } from "uuid";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { Language } from "src/app/shared/type/language";
import cz from "../../i18n/cz.json";
import de from "../../i18n/de.json";
import en from "../../i18n/en.json";
import es from "../../i18n/es.json";
import fr from "../../i18n/fr.json";
import ja from "../../i18n/ja.json";
import lt from "../../i18n/lt.json";
import nl from "../../i18n/nl.json";
import sv from "../../i18n/sv.json";
import { TimeOrDatePipe } from "../../pipe/timeOrDay";

@Component({
    selector: "oe-schedule-task-form-daily",
    templateUrl: "./daily.html",
    imports: [TimeOrDatePipe, CommonUiModule, NgxSpinnerModule, ReactiveFormsModule],
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [
        `
            .datetime-button {
                &::part(native) {
                    background-color: var(--ion-color-toolbar-primary);
                }

                &::part(content) {
                    padding: 0 !important;
                }
            }

            .picker-opts {
                --background: transparent;
                --wheel-highlight-background: transparent;
            }

            .button-grid {
                width: max-content;
                margin: 0 auto;
                background: transparent;

                ion-row {
                    display: grid;
                    grid-template-columns: repeat(2, 1fr);
                }
            }
        `,
    ],
})
export class TaskFormTimeComponent {
    public startTime: ModelSignal<string | null> = model<string | null>(null);
    public endTime: ModelSignal<string | null> = model<string | null>(null);
    protected readonly spinnerId: string = uuidv4();

    protected readonly timeFields: ReadonlyArray<{
        key: string;
        label: string;
        id: string;
        signal: ModelSignal<string | null>;
    }> = [
        {
            key: "start",
            label: this.translate.instant("JS_SCHEDULE.START"),
            id: "-start-time",
            signal: this.startTime,
        },
        {
            key: "end",
            label: this.translate.instant("JS_SCHEDULE.END"),
            id: "-end-time",
            signal: this.endTime,
        },
    ];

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

    protected setTime(event: CustomEvent, signal: ModelSignal<string | null>) {
        signal.set(event.detail.value ?? this.convertTo15Min(new Date()));
    }

    private convertTo15Min(date: Date): ReturnType<Date["toISOString"]> {
        const minutes = date.getMinutes();
        const snapped = Math.round(minutes / 15) * 15;
        const d = new Date(date);
        d.setMinutes(snapped, 0, 0);
        return d.toISOString();
    }
}
