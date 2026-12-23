import { ChangeDetectionStrategy, Component, input } from "@angular/core";
import { LiveDataService } from "src/app/edge/live/livedataservice";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { ComponentsBaseModule } from "src/app/shared/components/components.module";
import { AbstractModal } from "src/app/shared/components/modal/abstractModal";
import { JsCalendar } from "src/app/shared/components/schedule/js-calendar-task";
import { SinglePayloadFactory } from "src/app/shared/components/schedule/payload-factory";
import { ScheduleSingleComponent } from "src/app/shared/components/schedule/schedule-st";
import { DataService } from "src/app/shared/components/shared/dataservice";
import { GridLimitPayload } from "./grid-limit-payload";

@Component({
    selector: "oe-common-grid-buy-limit-schedule",
    templateUrl: "./buy-limit.html",
    standalone: true,
    providers: [{ provide: DataService, useClass: LiveDataService }],
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [ComponentsBaseModule, CommonUiModule, ScheduleSingleComponent],
})
export class CommonGridBuyLimitScheduleComponent extends AbstractModal {
    public readonly taskFilter = input<(task: JsCalendar.Task) => boolean>(() => true);
    public readonly componentId = input<string | null>(null);
    private readonly payloadFactory = new SinglePayloadFactory(() => new GridLimitPayload(), "Manual");
}
