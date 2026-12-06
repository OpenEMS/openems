import { ChangeDetectionStrategy, Component, model } from "@angular/core";
import { FormsModule, ReactiveFormsModule } from "@angular/forms";
import { TranslateService } from "@ngx-translate/core";
import { NgxSpinnerModule } from "ngx-spinner";

import { CommonUiModule } from "src/app/shared/common-ui.module";
import { WeekDayOption, WeekDaySelectComponent } from "src/app/shared/components/weekday-select/weekday-select";
import { JsCalendar } from "../../js-calendar-task";

@Component({
    selector: "oe-schedule-task-form-weekly",
    templateUrl: "./weekly.html",
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [CommonUiModule, NgxSpinnerModule, FormsModule, ReactiveFormsModule, WeekDaySelectComponent],
})
export class TaskFormWeeklyComponent {
    public recurrenceRuleByDay = model.required<Extract<
        JsCalendar.Types.RecurrenceRule,
        { frequency: "weekly" }
    > | null>();

    private readonly dayOptions: WeekDayOption[];

    constructor(translate: TranslateService) {
        this.dayOptions = JsCalendar.WeekDays.getWeekDays(translate).map(
            (info) => <WeekDayOption>{ key: info.key, displayName: info.displayName },
        );
    }

    protected setDays(newValue: string[]) {
        this.recurrenceRuleByDay.update((el) => {
            if (el == null) {
                return el;
            }
            el.byDay = newValue as JsCalendar.WeekDays.WeekDayKey[];
            return el;
        });
    }
}
