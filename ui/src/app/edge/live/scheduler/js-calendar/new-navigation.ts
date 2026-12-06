import { ChangeDetectionStrategy, Component } from "@angular/core";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { ComponentsBaseModule } from "src/app/shared/components/components.module";
import { AbstractModal } from "src/app/shared/components/modal/abstractModal";
import { OneTasksComponent } from "src/app/shared/components/schedule/one-tasks/one-tasks";
import { SinglePayloadFactory } from "src/app/shared/components/schedule/payload-factory";
import { SharedSchedulerJsCalendar } from "./shared-scheduler-js-calendar";

@Component({
    selector: "oe-controller-evse-single-home",
    templateUrl: "./new-navigation.html",
    standalone: true,
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [CommonUiModule, ComponentsBaseModule, OneTasksComponent],
})
export class SchedulerJsCalendarComponent extends AbstractModal {
    protected payloadFactory = new SinglePayloadFactory(
        () => new SharedSchedulerJsCalendar.SchedulerJsCalendarPayload(),
        "Manual",
    );
}
