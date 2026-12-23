import { ChangeDetectionStrategy, Component, model } from "@angular/core";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { AddTaskComponent } from "src/app/shared/components/schedule/add/add-task.component";
import { JsCalendarAddTaskComponent } from "src/app/shared/components/schedule/js-calendar-add-task";
import { SinglePayloadFactory } from "src/app/shared/components/schedule/payload-factory";
import { CONVERT_TO_MODE_LABEL, PropertyMode } from "../../../shared/shared";
import { HeatManualPayload } from "../../js-calendar-utils";

@Component({
    templateUrl: "./add.html",
    standalone: true,
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [AddTaskComponent, CommonUiModule],
})
export class HeatAddTaskComponent extends JsCalendarAddTaskComponent {
    protected payload = model(new HeatManualPayload());
    protected payloadFactory = new SinglePayloadFactory(() => new HeatManualPayload(), "Manual");
    protected modeOptions: { value: PropertyMode; label: string }[] = Object.values(PropertyMode).map((mode) => ({
        value: mode,
        label: CONVERT_TO_MODE_LABEL(this.translate)(mode),
    }));
    protected isAskomaReadOnly: boolean = false;

    setValue(event: CustomEvent) {
        this.payload.update((el) => {
            el.setValue({ mode: event.detail.value });
            return el;
        });
    }

    protected override updateComponent(): void {
        this.isAskomaReadOnly =
            this.component?.factoryId === "Heat.Askoma" && this.component.properties?.readOnly === true;
    }
}
