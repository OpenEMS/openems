import { ChangeDetectionStrategy, Component, inject, Injector, Input, model } from "@angular/core";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { PayloadFactory } from "src/app/shared/components/schedule/payload-factory";
import { ComponentJsonApiRequest } from "src/app/shared/jsonrpc/request/componentJsonApiRequest";
import { GetOneTasks } from "src/app/shared/jsonrpc/request/getOneTasks";
import { GetOneTasksResponse, OneTask } from "src/app/shared/jsonrpc/response/getOneTasksResponse";
import { RouteService } from "src/app/shared/service/route/route.service";
import { EdgeConfig } from "../../edge/edgeconfig";
import { AbstractModal } from "../../modal/abstractModal";
import { JsCalendar } from "../js-calendar-task";

@Component({
    selector: "oe-components-scheduler-one-tasks",
    templateUrl: "./one-tasks.html",
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [CommonUiModule],
})
export class OneTasksComponent extends AbstractModal {
    @Input({ required: true }) public payloadFactory!: PayloadFactory;
    public componentId = model<EdgeConfig.Component["id"] | null>(null);

    private oneTasks: OneTask[] = [];

    private readonly routeService = inject(RouteService);
    private readonly injector = inject(Injector);

    protected override onIsInitialized(): void {
        const now = new Date(Date.now());
        const THREE_DAYS_FROM_NOW = new Date(Date.now() + 3 * 24 * 60 * 60 * 1000); // 3 days in milliseconds

        const componentId = this.componentId() ?? this.routeService.getRouteParam<string>("componentId");

        if (this.edge == null || componentId == null) {
            return;
        }

        this.edge
            .sendRequest<GetOneTasksResponse>(
                this.websocket,
                new ComponentJsonApiRequest({
                    componentId: componentId,
                    payload: new GetOneTasks(now.toISOString(), THREE_DAYS_FROM_NOW.toISOString()),
                }),
            )
            .then((response) => {
                this.oneTasks = response.result.oneTasks.map((item) => {
                    const payloadClass =
                        item.payload != null &&
                        typeof item.payload === "object" &&
                        "class" in item.payload &&
                        typeof item.payload.class === "string"
                            ? item.payload.class
                            : null;
                    let payload = this.payloadFactory.createDefaultPayload();
                    if (payloadClass != null) {
                        try {
                            payload = this.payloadFactory.createPayload(payloadClass);
                        } catch {
                            payload = this.payloadFactory.createDefaultPayload();
                        }
                    }
                    return {
                        uid: item.uid,
                        start: item.start,
                        end: JsCalendar.Utils.calculateEndTimeFromDuration(item?.start ?? null, item?.duration ?? null),
                        duration: payload.toOneTasks(item, this.injector),
                    } as OneTask;
                });
            })
            .catch((err: unknown) => {
                console.error("Error fetching oneTasks:", err);
            });
    }
}
