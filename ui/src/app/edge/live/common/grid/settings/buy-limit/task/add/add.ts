import { ChangeDetectionStrategy, Component, model } from "@angular/core";
import { GridLimitPayload } from "src/app/edge/live/common/grid/settings/buy-limit/grid-limit-payload";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { AddTaskComponent } from "src/app/shared/components/schedule/add/add-task.component";
import { TaskFormComponent } from "src/app/shared/components/schedule/form/task-form.component";
import { JsCalendarAddTaskComponent } from "src/app/shared/components/schedule/js-calendar-add-task";
import { TSignalValue } from "src/app/shared/type/utility";

@Component({
    selector: "oe-common-grid-schedule-add",
    templateUrl: "./add.html",
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [AddTaskComponent, CommonUiModule],
})
export class CommonGridAddTaskComponent extends JsCalendarAddTaskComponent {
    public allowedPeriods = model<TSignalValue<TaskFormComponent["allowedPeriods"]>>(["daily"]);
    public payload = model<GridLimitPayload>(new GridLimitPayload());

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
