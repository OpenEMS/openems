// @ts-strict-ignore
import { ChangeDetectionStrategy, Component, inject } from "@angular/core";
import { LiveDataService } from "src/app/edge/live/livedataservice";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { ComponentsBaseModule } from "src/app/shared/components/components.module";
import { EditTaskComponent } from "src/app/shared/components/schedule/edit/edit-task.component";
import { JsCalendarEditTaskComponent } from "src/app/shared/components/schedule/js-calendar-edit-task";
import { PayloadFactory } from "src/app/shared/components/schedule/payload-factory";
import { DataService } from "src/app/shared/components/shared/dataservice";
import { UserService } from "src/app/shared/service/user.service";
import { EvsePayloadFactory } from "../payloads/evse-payloads";

@Component({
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
export class EvseEditTaskComponent extends JsCalendarEditTaskComponent {
    protected payloadFactory: PayloadFactory | null = null;

    private userService = inject(UserService);

    protected override onIsInitialized() {
        super.onIsInitialized();
        this.payloadFactory = new EvsePayloadFactory(this.edge, this.userService);
    }
}
