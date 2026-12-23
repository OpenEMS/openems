import { Component, model, ChangeDetectionStrategy } from "@angular/core";
import { LiveDataService } from "src/app/edge/live/livedataservice";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { ComponentsBaseModule } from "src/app/shared/components/components.module";
import { AbstractModal } from "src/app/shared/components/modal/abstractModal";
import { SinglePayloadFactory } from "src/app/shared/components/schedule/payload-factory";
import { ScheduleComponent, ScheduleVM } from "src/app/shared/components/schedule/schedule.component";
import { DataService } from "src/app/shared/components/shared/dataservice";
import { SharedSchedulerJsCalendar } from "../shared-scheduler-js-calendar";

@Component({
    templateUrl: "./schedule.component.html",
    standalone: true,
    providers: [{ provide: DataService, useClass: LiveDataService }],
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [ScheduleComponent, ComponentsBaseModule, CommonUiModule],
})
export class ScheduleJsCalendarComponent extends AbstractModal {
    protected schedule = model<ScheduleVM[]>([]);
    protected payloadFactory = new SinglePayloadFactory(
        () => new SharedSchedulerJsCalendar.SchedulerJsCalendarPayload(),
        "Manual",
    );
}
