import { Injector, Type } from "@angular/core";
import { ValidationErrors } from "@angular/forms";
import { TranslateService } from "@ngx-translate/core";
import { ValidationResult } from "json-schema";
import { ControllerEvseSingleShared } from "src/app/edge/live/Controller/Evse/shared/shared";
import { JsCalendar } from "src/app/shared/components/schedule/js-calendar-task";
import { PayloadFactory, PayloadInfo } from "src/app/shared/components/schedule/payload-factory";
import { Converter } from "src/app/shared/components/shared/converter";
import { Formatter } from "src/app/shared/components/shared/formatter";
import { OneTask } from "src/app/shared/jsonrpc/response/getOneTasksResponse";
import { UserService } from "src/app/shared/service/user.service";
import { Edge } from "src/app/shared/shared";
import { Mode } from "../../../chargemode/chargemode";
import { EvseManualPayloadComponent } from "./manual";
import { EvseSmartPayloadComponent } from "./smart";
import OpenEMSPayload = JsCalendar.OpenEMSPayload;

const PAYLOAD_CLASS_MANUAL = "Manual";
const PAYLOAD_CLASS_SMART = "Smart";

export abstract class EvsePayload<T> extends JsCalendar.OpenEMSPayload<T> {
    public toOpenEMSPayload(): {} {
        return {
            "openems.io:payload": this.value,
        };
    }
}

export interface EvseManualPayloadData {
    mode: Mode;
    class: string;
}

export class EvseManualPayload extends EvsePayload<EvseManualPayloadData> {
    public override get uiFormComponent(): Type<unknown> | null {
        return EvseManualPayloadComponent;
    }

    public override toOneTasks<T extends { mode?: string | null }>(
        task: OneTask<T>,
        injector: Injector,
    ): string | null {
        const translateService = injector.get(TranslateService);
        return ControllerEvseSingleShared.CONVERT_TO_MODE_LABEL(translateService)(task?.payload?.mode ?? null);
    }

    public override update(task: JsCalendar.Task) {
        const taskPayload = task["openems.io:payload"] as { mode: Mode };
        const value = taskPayload && "mode" in taskPayload ? taskPayload["mode"] : null;
        if (value != null) {
            this.setValue({ class: PAYLOAD_CLASS_MANUAL, mode: value });
        }
    }

    public override toPayloadText(injector: Injector): string | null {
        const translateService = injector.get(TranslateService);
        return (
            translateService.instant("EVSE_SINGLE.SCHEDULE.MODE") +
            " " +
            ControllerEvseSingleShared.CONVERT_TO_MODE_LABEL(translateService)(this.value?.mode ?? null)
        );
    }
}

export interface EvseSmartPayloadData {
    whToCharge?: number;
    class: string;
}

export class EvseSmartPayload extends EvsePayload<EvseSmartPayloadData> {
    constructor() {
        super();
        this.setValue({ class: PAYLOAD_CLASS_SMART });
    }

    public override get uiFormComponent(): Type<unknown> | null {
        return EvseSmartPayloadComponent;
    }

    public override hasStartDate(): boolean {
        return false;
    }

    public override toOneTasks<T extends { totalWhToCharge?: number; alreadyChargedWh?: number; end?: string }>(
        task: OneTask<T>,
        injector: Injector,
    ): string | null {
        const formatKwh = (value: number | null) =>
            Converter.IF_NUMBER(value, (wh) => Formatter.FORMAT_KILO_WATT_HOURS(wh / 1000, "1.0-1"));
        const totalWhToCharge = formatKwh(task?.payload?.totalWhToCharge ?? null);
        const chargedWh = formatKwh(task?.payload?.alreadyChargedWh ?? null);
        return injector.get(TranslateService).instant("EVSE_SINGLE.SCHEDULE.SMART_EVENTS.TASK_PROGRESS", {
            chargedWh,
            totalWhToCharge,
        });
    }

    public override update(task: JsCalendar.Task) {
        const taskPayload = task["openems.io:payload"] as { whToCharge: number };
        const whToCharge = taskPayload && "whToCharge" in taskPayload ? taskPayload["whToCharge"] : null;
        if (whToCharge != null) {
            this.setValue({
                class: PAYLOAD_CLASS_SMART,
                whToCharge: whToCharge,
            });
        }
    }

    public override toPayloadText(injector: Injector): string | null {
        const whToCharge = this.value?.whToCharge;
        if (whToCharge == null) {
            return null;
        }
        const translateService = injector.get(TranslateService);
        return translateService.instant("EVSE_SINGLE.SCHEDULE.SMART_EVENTS.TASK_TITLE", {
            kwh: whToCharge / 1000,
        });
    }

    public override validator(translate: TranslateService): ValidationResult {
        const errors: ValidationErrors[] = [];
        if (this.value == null || this.value.whToCharge == null || this.value.whToCharge < 1) {
            errors.push({
                message: translate.instant("EVSE_SINGLE.SCHEDULE.MISSING_SESSION_ENERGY"),
                property: "whToCharge",
            });
        }

        return <ValidationResult>{
            valid: errors.length === 0,
            errors: errors,
        };
    }
}

export class EvsePayloadFactory extends PayloadFactory {
    constructor(
        private edge: Edge | null,
        private userService: UserService,
    ) {
        super();
    }

    public areSmartEventsSupported(): boolean {
        return this.edge != null && this.edge.isVersionAtLeast("2026.12.1");
    }

    public override getPayloadInfos(injector: Injector): PayloadInfo[] {
        const translate = injector.get(TranslateService);

        return [
            {
                key: PAYLOAD_CLASS_MANUAL,
                displayText: translate.instant("EVSE_SINGLE.SCHEDULE.MANUAL_EVENTS.TITLE"),
                description: translate.instant("EVSE_SINGLE.SCHEDULE.MANUAL_EVENTS.DESCRIPTION"),
            },
            this.areSmartEventsSupported()
                ? {
                      key: PAYLOAD_CLASS_SMART,
                      displayText: translate.instant("EVSE_SINGLE.SCHEDULE.SMART_EVENTS.TITLE"),
                      description: translate.instant("EVSE_SINGLE.SCHEDULE.SMART_EVENTS.DESCRIPTION"),
                  }
                : null,
        ].filter((x) => x != null);
    }

    public override createPayload(key: string): JsCalendar.OpenEMSPayload<unknown> {
        switch (key) {
            case PAYLOAD_CLASS_MANUAL:
                return new EvseManualPayload();
            case PAYLOAD_CLASS_SMART:
                return new EvseSmartPayload();
            default:
                throw new Error("Unsupported payload key: " + key);
        }
    }

    public override createDefaultPayload(): OpenEMSPayload<unknown> {
        return this.createPayload(PAYLOAD_CLASS_MANUAL);
    }

    public override getPayloadKey(payload: JsCalendar.OpenEMSPayload<unknown>): string | null {
        if (payload instanceof EvseManualPayload) {
            return PAYLOAD_CLASS_MANUAL;
        } else if (payload instanceof EvseSmartPayload) {
            return PAYLOAD_CLASS_SMART;
        } else {
            return null;
        }
    }
}
