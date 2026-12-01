import { ChangeDetectionStrategy, Component, model } from "@angular/core";
import { FormsModule, ReactiveFormsModule } from "@angular/forms";
import { TranslateService } from "@ngx-translate/core";
import { NgxSpinnerModule } from "ngx-spinner";
import { v4 as uuidv4 } from "uuid";

import { CommonUiModule } from "src/app/shared/common-ui.module";
import { WeekDayOption, WeekDaySelectComponent } from "src/app/shared/components/weekday-select/weekday-select";
import { TIntRange } from "src/app/shared/type/utility";
import { JsCalendar } from "../../js-calendar-task";

@Component({
    selector: "oe-schedule-task-form-monthly",
    templateUrl: "./monthly.html",
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [CommonUiModule, NgxSpinnerModule, FormsModule, ReactiveFormsModule, WeekDaySelectComponent],
})
export class TaskFormMonthlyComponent {
    public recurrenceRuleByDay = model.required<Extract<
        JsCalendar.Types.RecurrenceRule,
        {
            frequency: "monthly";
            byDay: {
                day: JsCalendar.WeekDays.WeekDayKey | null;
                nthOfPeriod: TIntRange<1, 5> | null;
            }[];
        }
    > | null>();

    protected readonly nthOfPeriodSelection: number[] = [1, 2, 3, 4];
    protected readonly spinnerId: string = uuidv4();
    protected dayOptions: WeekDayOption[];

    constructor(translate: TranslateService) {
        this.dayOptions = JsCalendar.WeekDays.getWeekDays(translate).map(
            (info) => <WeekDayOption>{ key: info.key, displayName: info.displayName },
        );
    }

    protected add(): void {
        this.recurrenceRuleByDay.update((el) => {
            if (el !== null) {
                el.byDay ??= [];
                el.byDay?.push({ day: null, nthOfPeriod: null });
            }
            return el;
        });
    }

    protected remove(i: number): void {
        this.recurrenceRuleByDay.update((el) => {
            if (el !== null) {
                el.byDay ??= [];
                el.byDay = el.byDay?.filter((_el, index) => index !== i) ?? [];
            }
            return el;
        });
    }

    protected setDay(item: MonthlyByDay, value: string) {
        item.day = value as JsCalendar.WeekDays.WeekDayKey;
    }

    protected setNthOfPeriod(item: MonthlyByDay, event: CustomEvent) {
        item.nthOfPeriod = event.detail.value;
    }
}

type Monthly = JsCalendar.Types.RuleOf<"monthly">;
type MonthlyByDay = Monthly["byDay"][number];
