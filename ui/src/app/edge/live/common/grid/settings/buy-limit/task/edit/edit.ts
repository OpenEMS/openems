import { ChangeDetectionStrategy, Component, model } from "@angular/core";
import { GridLimitPayload } from "src/app/edge/live/common/grid/settings/buy-limit/grid-limit-payload";
import { LiveDataService } from "src/app/edge/live/livedataservice";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { ComponentsBaseModule } from "src/app/shared/components/components.module";
import { EditTaskComponent } from "src/app/shared/components/schedule/edit/edit-task.component";
import { TaskFormComponent } from "src/app/shared/components/schedule/form/task-form.component";
import { JsCalendarEditTaskComponent } from "src/app/shared/components/schedule/js-calendar-edit-task";
import { DataService } from "src/app/shared/components/shared/dataservice";
import { TSignalValue } from "src/app/shared/type/utility";

@Component({
    selector: "oe-common-grid-schedule-edit",
    templateUrl: "./edit.html",
    imports: [CommonUiModule, EditTaskComponent, ComponentsBaseModule],
    providers: [{ provide: DataService, useClass: LiveDataService }],
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [
        `
            ::ng-deep formly-form {
                height: 100% !important;
            }
        `,
    ],
})
export class CommonGridEditTaskComponent extends JsCalendarEditTaskComponent {
    public allowedPeriods = model<TSignalValue<TaskFormComponent["allowedPeriods"]>>(["daily"]);
    public payload = model<GridLimitPayload>(new GridLimitPayload());

    protected setPower(event: CustomEvent<{ value: string | number | null }>): void {
        this.payload.update((el) => {
            el.setValue({
                power: Number(event.detail.value),
                type: "SOFT",
            });

            return el;
        });
    }
}
