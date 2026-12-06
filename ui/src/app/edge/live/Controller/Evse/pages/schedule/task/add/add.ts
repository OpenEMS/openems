import { ChangeDetectionStrategy, Component, inject, model } from "@angular/core";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { AddTaskComponent } from "src/app/shared/components/schedule/add/add-task.component";
import { JsCalendarAddTaskComponent } from "src/app/shared/components/schedule/js-calendar-add-task";
import { UserService } from "src/app/shared/service/user.service";
import { EvseManualPayload, EvsePayload, EvsePayloadFactory } from "../payloads/evse-payloads";

@Component({
    selector: "oe-evse",
    templateUrl: "./add.html",
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [AddTaskComponent, CommonUiModule],
})
export class EvseAddTaskComponent extends JsCalendarAddTaskComponent {
    public payload = model<EvsePayload<unknown>>(new EvseManualPayload());

    private payloadFactory: EvsePayloadFactory | null = null;

    private userService = inject(UserService);

    protected override onIsInitialized() {
        super.onIsInitialized();
        this.payloadFactory = new EvsePayloadFactory(this.edge, this.userService);
    }
}
