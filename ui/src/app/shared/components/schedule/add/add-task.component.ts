import { Location } from "@angular/common";
import { ChangeDetectionStrategy, Component, inject, input, Input, model, OnInit } from "@angular/core";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { PayloadFactory } from "src/app/shared/components/schedule/payload-factory";
import { SchedulePayloadSelectionComponent } from "src/app/shared/components/schedule/payload-selection/payload-selection";
import { JsonRpcUtils } from "src/app/shared/jsonrpc/jsonrpcutils";
import { ComponentJsonApiRequest } from "src/app/shared/jsonrpc/request/componentJsonApiRequest";
import { DateUtils } from "src/app/shared/utils/date/dateutils";
import { ComponentsBaseModule } from "../../components.module";
import { EdgeConfig } from "../../edge/edgeconfig";
import { validateTaskInputs } from "../form/task-form-validation";
import { TaskFormComponent } from "../form/task-form.component";
import { JsCalendarAddTaskComponent } from "../js-calendar-add-task";
import { JsCalendar } from "../js-calendar-task";

@Component({
    selector: "oe-components-scheduler-add-task",
    templateUrl: "./add-task.component.html",
    standalone: true,
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [CommonUiModule, TaskFormComponent, ComponentsBaseModule, SchedulePayloadSelectionComponent],
})
export class AddTaskComponent extends JsCalendarAddTaskComponent implements OnInit {
    @Input({ required: true }) public payloadFactory!: PayloadFactory;
    @Input() public allowedPeriods: JsCalendar.Types.RecurrenceRule["frequency"][] = ["daily", "weekly", "monthly"];
    public readonly componentId = input<string | null>(null);

    public payload = model<JsCalendar.OpenEMSPayload<unknown>>(new JsCalendar.BaseOpenEMSPayload());
    public startTime = model<string | null>(null);
    public endTime = model<string | null>(null);
    public recurrenceRuleByDay = model<JsCalendar.Types.RecurrenceRule | null>(null);

    private location: Location = inject(Location);

    public override ngOnInit() {
        super.ngOnInit();
        this.payload.set(this.payloadFactory.createDefaultPayload());
    }

    protected override updateComponent(config: EdgeConfig): void {
        const componentId = this.componentId() ?? this.routeService.getRouteParam<string>("componentId");
        this.component = config.getComponentSafely(componentId);
    }

    protected async saveTaskToEdge() {
        if (this.validateInputs() === false || this.endTime() === null) {
            return;
        }

        const startDate = this.payload().hasStartDate()
            ? DateUtils.stringToDate(this.startTime())
            : DateUtils.stringToDate(this.endTime());
        const endDate = DateUtils.stringToDate(this.endTime());
        const validatorResult = this.payload().validator(this.translate);

        if (validatorResult.valid == false) {
            this.service.toast(validatorResult.errors.map((el) => el.message).join(","), "danger");
            return;
        }

        if (DateUtils.isDateBefore(endDate, startDate)) {
            this.service.toast(this.translate.instant("JS_SCHEDULE.VALIDATION_ERROR_6"), "danger");
            return;
        }
        const recurrenceRuleByDay = this.recurrenceRuleByDay();
        const localDateTime = JsCalendar.Utils.formatIsoLocalDateTime(startDate);

        if (localDateTime == null || recurrenceRuleByDay == null) {
            return;
        }

        const task: JsCalendar.Task = {
            "@type": "Task",
            start: localDateTime,
            recurrenceRules: recurrenceRuleByDay ? [recurrenceRuleByDay] : [],
            ...JsCalendar.Utils.computeIsoDuration(startDate, endDate),
            ...this.payload().toOpenEMSPayload(),
        };

        if (this.edge === null || this.component === null) {
            return;
        }

        const [err] = await JsonRpcUtils.handle(
            this.edge.sendRequest(
                this.websocket,
                new ComponentJsonApiRequest({
                    componentId: this.component.id,
                    payload: new JsCalendar.AddTaskRequest({ task }),
                }),
            ),
        );

        if (err) {
            this.service.toast(this.translate.instant("JS_SCHEDULE.ADD_ERROR"), "danger");
            return;
        }

        this.service.toast(this.translate.instant("JS_SCHEDULE.ADD_SUCCESS"), "success");
        this.resetFields();
        this.location.back();
    }

    private validateInputs(): boolean {
        const result = validateTaskInputs(
            this.startTime(),
            this.endTime(),
            this.payload(),
            this.recurrenceRuleByDay(),
            this.translate,
        );

        if (!result.valid) {
            this.service.toast(result.message!, "danger");
            return false;
        }

        return true;
    }

    private resetFields(): void {
        this.startTime.set(null);
        this.endTime.set(null);
        this.recurrenceRuleByDay.set(null);
    }
}
