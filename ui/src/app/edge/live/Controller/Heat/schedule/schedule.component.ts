import { ChangeDetectionStrategy, Component, model } from "@angular/core";
import { filter, take } from "rxjs";
import { LiveDataService } from "src/app/edge/live/livedataservice";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { ComponentsBaseModule } from "src/app/shared/components/components.module";
import { AbstractModal } from "src/app/shared/components/modal/abstractModal";
import { SinglePayloadFactory } from "src/app/shared/components/schedule/payload-factory";
import { ScheduleComponent, ScheduleVM } from "src/app/shared/components/schedule/schedule.component";
import { DataService } from "src/app/shared/components/shared/dataservice";
import { ChannelAddress } from "src/app/shared/shared";
import { EdgeConfig } from "../../../../../shared/components/edge/edgeconfig";
import { HeatManualPayload } from "./js-calendar-utils";

@Component({
    selector: "oe-controller-heat-schedule",
    templateUrl: "./schedule.component.html",
    standalone: true,
    providers: [{ provide: DataService, useClass: LiveDataService }],
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [ScheduleComponent, ComponentsBaseModule, CommonUiModule],
})
export class HeatScheduleComponent extends AbstractModal {
    protected schedule = model<ScheduleVM[]>([]);
    protected channel: ChannelAddress | null = null;
    protected payloadFactory = new SinglePayloadFactory(() => new HeatManualPayload(), "Manual");
    protected isAskomaReadOnly: boolean = false;

    public override async updateComponent(config: EdgeConfig) {
        return new Promise<void>((res) => {
            this.route.params
                .pipe(
                    filter((params) => params != null),
                    take(1),
                )
                .subscribe((params) => {
                    this.component = config.getComponent(params.componentId);
                    this.channel = new ChannelAddress(params.componentId, "_PropertyMode");
                    this.isAskomaReadOnly =
                        this.component?.factoryId === "Heat.Askoma" && this.component.properties?.readOnly === true;
                    res();
                });
        });
    }
}
