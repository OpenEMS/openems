import { Injector } from "@angular/core";
import { TranslateService } from "@ngx-translate/core";
import { JsCalendar } from "src/app/shared/components/schedule/js-calendar-task";
import { OneTask } from "src/app/shared/jsonrpc/response/getOneTasksResponse";
import { CONVERT_TO_MODE_LABEL, PropertyMode } from "../shared/shared";

export class HeatManualPayload extends JsCalendar.OpenEMSPayload<{ mode: PropertyMode }> {
    public override toOneTasks<T extends { mode?: string | null }>(
        task: OneTask<T>,
        injector: Injector,
    ): string | null {
        const translateService = injector.get(TranslateService);
        return CONVERT_TO_MODE_LABEL(translateService)(task?.payload?.mode ?? null);
    }

    public toOpenEMSPayload(): {} {
        return {
            "openems.io:payload": this.value,
        };
    }

    public override update(task: JsCalendar.Task) {
        const taskPayload = task["openems.io:payload"] as { mode: string };
        const value = taskPayload && "mode" in taskPayload ? taskPayload["mode"] : null;
        if (value != null) {
            this.setValue({ mode: value as PropertyMode });
        }
    }

    public override toPayloadText(injector: Injector): string | null {
        const translateService = injector.get(TranslateService);
        return CONVERT_TO_MODE_LABEL(translateService)(this.value?.mode ?? null);
    }
}
