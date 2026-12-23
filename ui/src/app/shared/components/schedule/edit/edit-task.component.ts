import { Location } from "@angular/common";
import { ChangeDetectionStrategy, Component, inject, input, Input, model } from "@angular/core";
import { v4 as uuidv4 } from "uuid";
import { LiveDataService } from "src/app/edge/live/livedataservice";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { ComponentsBaseModule } from "src/app/shared/components/components.module";
import { validateTaskInputs } from "src/app/shared/components/schedule/form/task-form-validation";
import { PayloadFactory } from "src/app/shared/components/schedule/payload-factory";
import { DataService } from "src/app/shared/components/shared/dataservice";
import { JsonRpcUtils } from "src/app/shared/jsonrpc/jsonrpcutils";
import { ComponentJsonApiRequest } from "src/app/shared/jsonrpc/request/componentJsonApiRequest";
import { DeleteTask } from "src/app/shared/jsonrpc/request/deleteTaskRequest";
import { GetAllTasks } from "src/app/shared/jsonrpc/request/getAllTasks";
import { AssertionUtils } from "src/app/shared/utils/assertions/assertions.utils";
import { DateUtils } from "src/app/shared/utils/date/dateutils";
import { EdgeConfig } from "../../edge/edgeconfig";
import { TaskFormComponent } from "../form/task-form.component";
import { JsCalendarEditTaskComponent } from "../js-calendar-edit-task";
import { JsCalendar } from "../js-calendar-task";

@Component({
    selector: "oe-components-scheduler-edit-task",
    templateUrl: "./edit-task.component.html",
    imports: [CommonUiModule, ComponentsBaseModule, TaskFormComponent],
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
export class EditTaskComponent extends JsCalendarEditTaskComponent {
    @Input({ required: true }) public payloadFactory!: PayloadFactory;
    @Input() public allowedPeriods: JsCalendar.Types.RecurrenceRule["frequency"][] = ["daily", "weekly", "monthly"];
    public readonly componentId = input<string | null>(null);

    public startTime = model<string | null>(null);
    public endTime = model<string | null>(null);
    public payload = model<JsCalendar.OpenEMSPayload<unknown>>(new JsCalendar.BaseOpenEMSPayload());
    public recurrenceRuleByDay = model<JsCalendar.Types.RecurrenceRule | null>(null);

    protected readonly spinnerId: string = uuidv4();
    protected resolvedComponentId: string | null = null;
    protected uid: string | null = null;
    protected initialized: boolean = false;

    private readonly location = inject(Location);

    public override onIsInitialized() {
        this.initialize().then(
            () => {},
            (err) => {
                console.error("Failed to initialize task edit", err);
            },
        );
    }

    protected async initialize() {
        const url = this.routeService.currentUrl();
        if (url === null) {
            return;
        }

        const componentId = this.resolvedComponentId;
        const taskId = this.routeService.getQueryParam<string>("taskId");

        this.uid = taskId;

        if (this.edge === null) {
            return;
        }

        AssertionUtils.assertIsDefined(componentId);

        const [err, _result] = await JsonRpcUtils.handle(
            this.edge.sendRequest(
                this.websocket,
                new ComponentJsonApiRequest({
                    componentId: componentId,
                    payload: new GetAllTasks(),
                }),
            ),
        );

        if (err) {
            console.error("Error fetching tasks:", err);
            return;
        }

        const result = _result as JsCalendar.GetAllTasksResponse;
        const task = result.result.tasks.find((t) => t.uid === this.uid);

        if (task === null || task === undefined) {
            console.warn("Task with the given UID not found.");
            return;
        }

        const start = JsCalendar.Utils.normalizeDateString(task.start);

        this.startTime.set(start);
        this.endTime.set(JsCalendar.Utils.calculateEndTimeFromDuration(start, task?.duration ?? null));
        this.recurrenceRuleByDay.set(task.recurrenceRules?.[0] ?? null);
        this.payload.set(this.payloadFactory.decodePayloadFromTask(task) ?? this.payloadFactory.createDefaultPayload());

        this.initialized = true;
    }

    protected override updateComponent(config: EdgeConfig): void {
        const componentId = this.componentId() ?? this.routeService.getRouteParam<string>("componentId");
        this.resolvedComponentId = componentId;
        if (componentId == null) {
            return;
        }
        this.component = config.getComponent(componentId);
    }

    protected async saveTask(): Promise<void> {
        const startTime = this.startTime();
        const endTime = this.endTime();
        const payload = this.payload();
        if (!this.validateInputs()) {
            return;
        }

        if (payload === null || endTime === null || (payload.hasStartDate() && startTime === null)) {
            return;
        }

        const validatorResult = payload.validator(this.translate);
        if (!validatorResult.valid) {
            this.service.toast(validatorResult.errors.map((el) => el.message).join(","), "danger");
            return;
        }

        const startDate = payload.hasStartDate() ? DateUtils.stringToDate(startTime) : DateUtils.stringToDate(endTime);
        const endDate = DateUtils.stringToDate(endTime);

        if (DateUtils.isDateBefore(endDate, startDate)) {
            this.service.toast(this.translate.instant("JS_SCHEDULE.VALIDATION_ERROR_6"), "danger");
            return;
        }

        const [start, duration] = [
            JsCalendar.Utils.formatIsoLocalDateTime(startDate),
            JsCalendar.Utils.computeIsoDuration(startDate, endDate),
        ];
        if (start == null) {
            this.service.toast(this.translate.instant("JS_SCHEDULE.VALIDATION_ERROR_7"), "danger");
            return;
        }

        const recurrenceRuleByDay = this.recurrenceRuleByDay();
        const task: JsCalendar.Types.UpdateTask = {
            "@type": "Task",
            uid: this.uid ?? "",
            start: start,
            recurrenceRules: recurrenceRuleByDay != null ? [recurrenceRuleByDay] : [],
            ...duration,
            ...this.payload()?.toOpenEMSPayload(),
        };

        const fullUrl = this.routeService?.getCurrentUrl() ?? null;
        if (fullUrl === null) {
            return;
        }

        const componentId = this.resolvedComponentId;

        if (this.edge === null || componentId === null) {
            return;
        }

        const [err] = await JsonRpcUtils.handle(
            this.edge.sendRequest(
                this.websocket,
                new ComponentJsonApiRequest({
                    componentId,
                    payload: new JsCalendar.UpdateTaskRequest({ task }),
                }),
            ),
        );

        if (err) {
            this.service.toast(this.translate.instant("JS_SCHEDULE.EDIT_ERROR"), "danger");
            return;
        }

        this.service.toast(this.translate.instant("JS_SCHEDULE.EDIT_SUCCESS"), "success");
        this.location.back();
    }

    protected async deleteTask(): Promise<void> {
        if (this.edge === null) {
            return;
        }

        if (this.resolvedComponentId === null || this.uid === null) {
            return;
        }

        const [err] = await JsonRpcUtils.handle(
            this.edge.sendRequest(
                this.websocket,
                new ComponentJsonApiRequest({
                    componentId: this.resolvedComponentId,
                    payload: new DeleteTask.Request({ uid: this.uid }),
                }),
            ),
        );

        if (err) {
            this.service.toast(this.translate.instant("JS_SCHEDULE.DELETE_ERROR"), "danger");
            return;
        }

        this.service.toast(this.translate.instant("JS_SCHEDULE.DELETE_SUCCESS"), "success");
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
}
