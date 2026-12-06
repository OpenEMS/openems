import { ChangeDetectionStrategy, Component, inject, model } from "@angular/core";
import { LiveDataService } from "src/app/edge/live/livedataservice";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { ComponentsBaseModule } from "src/app/shared/components/components.module";
import { EdgeConfig } from "src/app/shared/components/edge/edgeconfig";
import { AbstractModal } from "src/app/shared/components/modal/abstractModal";
import { SinglePayloadFactory } from "src/app/shared/components/schedule/payload-factory";
import { ScheduleComponent, ScheduleVM } from "src/app/shared/components/schedule/schedule.component";
import { DataService } from "src/app/shared/components/shared/dataservice";
import { RouteService } from "src/app/shared/service/route/route.service";
import { HeatpumpPayload } from "./heatpump-payload";

@Component({
    templateUrl: "./schedule.component.html",
    standalone: true,
    changeDetection: ChangeDetectionStrategy.Eager,
    providers: [{ provide: DataService, useClass: LiveDataService }],
    imports: [ScheduleComponent, ComponentsBaseModule, CommonUiModule],
})
export class ControllerIoHeatpumpScheduleComponent extends AbstractModal {
    protected schedule = model<ScheduleVM[]>([]);
    protected payloadFactory = new SinglePayloadFactory(() => new HeatpumpPayload(), "Manual");
    private readonly routeService: RouteService = inject(RouteService);

    protected override updateComponent(config: EdgeConfig): void {
        this.component = config.getComponentSafely(this.routeService.getRouteParam("componentId"));
    }
}
