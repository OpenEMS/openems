import { Injector } from "@angular/core";
import { TranslateService } from "@ngx-translate/core";
import { JsCalendar } from "src/app/shared/components/schedule/js-calendar-task";
import { OneTask } from "src/app/shared/jsonrpc/response/getOneTasksResponse";
import { BaseMode, CONVERT_TO_BASE_MODE_LABEL } from "../shared/shared";

export class HeatpumpPayload extends JsCalendar.OpenEMSPayload<{ baseMode: BaseMode }> {
    public override toOneTasks<T extends { baseMode?: BaseMode | null }>(
        task: OneTask<T>,
        injector: Injector,
    ): string | null {
        const translateService = injector.get(TranslateService);
        return CONVERT_TO_BASE_MODE_LABEL(translateService)(task?.payload?.baseMode ?? null);
    }

    public override toOpenEMSPayload(): {} {
        return { "openems.io:payload": this.value };
    }

    public override update(task: JsCalendar.Task) {
        const taskPayload = task["openems.io:payload"] as { baseMode: BaseMode };
        const value = taskPayload != null && "baseMode" in taskPayload ? taskPayload["baseMode"] : null;
        if (value != null) {
            this.setValue({ baseMode: value });
        }
    }

    public override toPayloadText(injector: Injector): string | null {
        const translateService = injector.get(TranslateService);
        return CONVERT_TO_BASE_MODE_LABEL(translateService)(this.value?.baseMode ?? null);
    }
}
