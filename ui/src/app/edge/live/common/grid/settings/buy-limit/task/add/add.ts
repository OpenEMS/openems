import { ChangeDetectionStrategy, Component, model } from "@angular/core";
import { GridLimitPayload } from "src/app/edge/live/common/grid/settings/buy-limit/grid-limit-payload";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { AddTaskComponent } from "src/app/shared/components/schedule/add/add-task.component";
import { JsCalendarAddTaskComponent } from "src/app/shared/components/schedule/js-calendar-add-task";
import { JsCalendar } from "src/app/shared/components/schedule/js-calendar-task";
import { SinglePayloadFactory } from "src/app/shared/components/schedule/payload-factory";

@Component({
    selector: "oe-common-grid-schedule-add",
    templateUrl: "./add.html",
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [AddTaskComponent, CommonUiModule],
})
export class CommonGridAddTaskComponent extends JsCalendarAddTaskComponent {
    public allowedPeriods: JsCalendar.Types.RecurrenceRule["frequency"][] = ["daily"];
    public payload = model<GridLimitPayload>(new GridLimitPayload());
    protected payloadFactory = new SinglePayloadFactory(() => new GridLimitPayload(), "Manual");

    protected setPower(event: CustomEvent<{ value: number | null }>): void {
        this.payload.update((el) => {
            el.setValue({
                power: Number(event.detail.value),
                type: "SOFT",
            });
            return el;
        });
    }
}
