import { Component, Input, ModelSignal, inject } from "@angular/core";
import { TranslateService } from "@ngx-translate/core";
import { Mode } from "src/app/edge/live/Controller/Evse/pages/chargemode/chargemode";
import { ControllerEvseSingleShared } from "src/app/edge/live/Controller/Evse/shared/shared";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { EvseManualPayload } from "../payloads/evse-payloads";

@Component({
    templateUrl: "./manual.html",
    imports: [CommonUiModule],
})
export class EvseManualPayloadComponent {
    @Input({ required: true }) public payload!: ModelSignal<EvseManualPayload>;

    protected translate = inject(TranslateService);

    protected modeOptions: { value: Mode; label: string }[] = Object.values(Mode).map((mode) => ({
        value: mode,
        label: ControllerEvseSingleShared.CONVERT_TO_MODE_LABEL(this.translate)(mode),
    }));

    setValue(event: CustomEvent) {
        this.payload.update((el) => {
            el.setValue({ class: "Manual", mode: event.detail.value });
            return el;
        });
    }
}
