import { CommonModule } from "@angular/common";
import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from "@angular/core";
import { FormGroup, ReactiveFormsModule } from "@angular/forms";
import { IonicModule } from "@ionic/angular";
import { FormlyModule } from "@ngx-formly/core";
import { LiveDataService } from "src/app/edge/live/livedataservice";
import { JsCalendar } from "src/app/shared/components/schedule/js-calendar-task";
import { TaskService } from "src/app/shared/components/schedule/task-service";
import { Converter } from "src/app/shared/components/shared/converter";
import { DataService } from "src/app/shared/components/shared/dataservice";
import { AbstractFormlyComponent, OeFormlyView } from "src/app/shared/components/shared/oe-formly-component";
import { ChannelAddress, CurrentData, EdgeConfig } from "src/app/shared/shared";
import { AssertionUtils } from "src/app/shared/utils/assertions/assertions.utils";
import { extractErrorMessage } from "src/app/shared/utils/error/error.utils";
import { FormUtils } from "src/app/shared/utils/form/form.utils";
import { SharedEssModes } from "../shared/ess-mode";
import { loadStorageTranslations } from "../shared/i18n/load-storage-translations";
import { EssOneShotFormModel, EssOneShotPayload, OneShotDirection, OneShotType, SharedEssOneShot } from "./shared";

@Component({
    selector: "oe-common-storage-manual-control",
    templateUrl: "../../../../../shared/components/formly/formly-field-modal/template.html",
    standalone: true,
    changeDetection: ChangeDetectionStrategy.OnPush,
    imports: [CommonModule, IonicModule, ReactiveFormsModule, FormlyModule],
    providers: [{ provide: DataService, useClass: LiveDataService }],
})
export class CommonStorageManualControlComponent extends AbstractFormlyComponent<EssOneShotFormModel> {
    protected override formlyWrapper: "formly-field-modal" | "formly-field-navigation" = "formly-field-navigation";
    private readonly unit: string = "W";

    private readonly taskService = inject(TaskService);
    private readonly activeSingleController = signal<EdgeConfig.Component | null>(null);
    private readonly actualMode = signal<number | null>(null);
    private readonly translationsLoaded = signal(false);
    private readonly translationsReady: Promise<void>;
    private isSubmitting = false;

    constructor() {
        super();

        this.translationsReady = loadStorageTranslations(this.translate).then(() => {
            this.translationsLoaded.set(true);
        });

        // Reactively update form status controls whenever ESS one-shot tasks or actual mode change.
        effect(() => {
            this.translationsLoaded();
            const single = this.activeSingleController();
            const actualMode = this.actualMode();
            const fg = this.form();
            if (single == null) {
                return;
            }
            const tasks = this.taskService.getTasks<Record<string, unknown>>(single.id)();
            const activeTask = this.findActiveOneShotTask(tasks);

            untracked(() => {
                this.syncActiveTaskToForm(fg, activeTask, actualMode);
            });
        });
    }

    protected override async generateView(): Promise<OeFormlyView<EssOneShotFormModel>> {
        await this.translationsReady;
        const edge = this.service.currentEdge();
        AssertionUtils.assertIsDefined(edge);

        const config = edge.getCurrentConfig();
        AssertionUtils.assertIsDefined(config);

        const singleController = SharedEssModes.getActiveSingleController(config);
        AssertionUtils.assertIsDefined(singleController);
        this.activeSingleController.set(singleController);

        const essId = this.getEssId(singleController);
        await this.taskService.fetchTasks<Record<string, unknown>>(singleController.id).catch(() => undefined);

        return SharedEssOneShot.getFormlyView(this.translate, singleController, edge, essId, this.unit, {
            onStart: () => {
                void this.startOneShot();
            },
            onCancel: () => {
                void this.cancelOneShot();
            },
            navigateToGridSettings: () => {
                this.navigationService.navigateAbsoluteById("grid-settings");
            },
            navigateToStorageSettings: () => {
                this.navigationService.navigateAbsoluteById("storage-settings");
            },
        });
    }

    protected override getFormGroup(): FormGroup {
        return SharedEssOneShot.getFormGroup();
    }

    protected override async getChannelAddresses(): Promise<ChannelAddress[]> {
        const single = this.resolveActiveSingleController();
        if (single == null) {
            return [];
        }
        return SharedEssOneShot.getChannelAddresses(
            this.getEssId(single),
            this.service.currentEdge()?.getCurrentConfig(),
            single.id,
        );
    }

    protected override onCurrentData(currentData: CurrentData): void {
        this.setFormControlSafelyWithBooleanChannel(
            this.form(),
            "isEssChargeFromGridAllowed",
            currentData,
            new ChannelAddress("_meta", SharedEssOneShot.CHANNEL_ID_META_IS_ESS_CHARGE_FROM_GRID_ALLOWED),
        );
        this.setFormControlSafelyWithBooleanChannel(
            this.form(),
            "isEssDischargeToGridAllowed",
            currentData,
            new ChannelAddress("_meta", SharedEssOneShot.CHANNEL_ID_META_IS_ESS_DISCHARGE_TO_GRID_ALLOWED),
        );
        const single = this.resolveActiveSingleController();
        if (single != null) {
            const rawMode = currentData.allComponents[new ChannelAddress(single.id, "ActualMode").toString()];
            this.actualMode.set(typeof rawMode === "number" ? rawMode : null);
        }
    }

    private async startOneShot(): Promise<void> {
        const single = this.activeSingleController();
        if (single == null || this.isSubmitting) {
            return;
        }

        const fg = this.form();
        const oneShotType: OneShotType = FormUtils.findFormControlSafely(fg, "oneShotType")?.value ?? "MANUAL";
        const rawTargetSoc: unknown = FormUtils.findFormControlSafely(fg, "targetSoc")?.value;
        const targetSoc = rawTargetSoc == null || rawTargetSoc === "" ? Number.NaN : Number(rawTargetSoc);
        if (!Number.isFinite(targetSoc) || targetSoc < 0 || targetSoc > 100) {
            this.service.toast(this.translate.instant("GENERAL.CHANGE_FAILED"), "danger");
            return;
        }

        const chargeAllowed = FormUtils.findFormControlSafely(fg, "isEssChargeFromGridAllowed")?.value;
        const dischargeAllowed = FormUtils.findFormControlSafely(fg, "isEssDischargeToGridAllowed")?.value;

        let task: JsCalendar.Task<EssOneShotPayload> | null = null;
        if (oneShotType === "SMART") {
            const timeOfUseState = SharedEssOneShot.getTimeOfUseTariffState(
                this.service.currentEdge()?.getCurrentConfig(),
                this.getEssId(single),
            );
            if (chargeAllowed === false || !timeOfUseState.chargeFromGridEnabled) {
                return;
            }
            const smartEndTime = String(
                FormUtils.findFormControlSafely(fg, "smartEndTime")?.value ?? SharedEssOneShot.DEFAULT_SMART_END_TIME,
            );
            task = SharedEssOneShot.buildSmartOneShotTask(smartEndTime, targetSoc);
            if (task == null) {
                this.service.toast(this.translate.instant("GENERAL.CHANGE_FAILED"), "danger");
                return;
            }
        } else {
            const direction: OneShotDirection =
                FormUtils.findFormControlSafely(fg, "manualDirection")?.value ?? "CHARGE";
            const power = Number(FormUtils.findFormControlSafely(fg, "manualPower")?.value);
            if (!Number.isFinite(power) || power <= 0) {
                this.service.toast(this.translate.instant("GENERAL.CHANGE_FAILED"), "danger");
                return;
            }
            const isBlocked =
                (direction === "CHARGE" && chargeAllowed === false) ||
                (direction === "DISCHARGE" && dischargeAllowed === false);
            if (isBlocked) {
                return;
            }
            task = SharedEssOneShot.buildManualOneShotTask(direction, power, targetSoc);
        }

        const newTask = task;
        await this.runTaskAction(async () => {
            const tasks = this.taskService.getTasks<Record<string, unknown>>(single.id)();
            const existing = this.findActiveOneShotTask(tasks);
            if (existing?.uid != null) {
                await this.taskService.deleteTask(single.id, existing.uid);
            }

            await this.taskService.addTask(single.id, newTask);
        });
    }

    private async cancelOneShot(): Promise<void> {
        const single = this.activeSingleController();
        if (single == null || this.isSubmitting) {
            return;
        }

        const tasks = this.taskService.getTasks<Record<string, unknown>>(single.id)();
        const activeTask = this.findActiveOneShotTask(tasks);
        if (activeTask?.uid == null) {
            return;
        }

        const taskUid = activeTask.uid;
        await this.runTaskAction(async () => {
            await this.taskService.deleteTask(single.id, taskUid);
        });
    }

    private runTaskAction(action: () => Promise<void>): Promise<void> {
        this.isSubmitting = true;
        this.service.startSpinner("formly-field-modal");
        return action()
            .then(() => {
                this.service.toast(this.translate.instant("GENERAL.CHANGE_ACCEPTED"), "success");
            })
            .catch((reason: unknown) => {
                const message = extractErrorMessage(reason);
                this.service.toast(
                    this.translate.instant("GENERAL.CHANGE_FAILED") + (message !== "" ? "\n" + message : ""),
                    "danger",
                );
            })
            .finally(() => {
                this.isSubmitting = false;
                this.service.stopSpinner("formly-field-modal");
            });
    }

    private syncActiveTaskToForm(
        fg: FormGroup,
        activeTask: JsCalendar.Task<EssOneShotPayload> | null,
        actualMode: number | null,
    ): void {
        if (!fg.contains("hasActiveTask")) {
            return;
        }

        if (activeTask == null) {
            this.applyActiveTaskState(fg, {
                hasActiveTask: false,
                activeTaskType: null,
                activeStatusText: this.translate.instant("GENERAL.OFF"),
            });
            return;
        }

        const statusText = SharedEssOneShot.formatActiveStatusText(this.translate, activeTask, actualMode);

        if (SharedEssOneShot.isSmartOneShotTask(activeTask) && activeTask["openems.io:payload"] != null) {
            this.applyActiveTaskState(fg, {
                hasActiveTask: true,
                activeTaskType: "SMART",
                activeStatusText: statusText,
                activeEndTimeText: SharedEssOneShot.computeSmartTaskEndTimeText(activeTask),
                activeTargetSocText: `${activeTask["openems.io:payload"].targetSoc} %`,
            });
            return;
        }

        if (SharedEssOneShot.isManualOneShotTask(activeTask) && activeTask["openems.io:payload"] != null) {
            const manualPayload = activeTask["openems.io:payload"];

            this.applyActiveTaskState(fg, {
                hasActiveTask: true,
                activeTaskType: "MANUAL",
                activeStatusText: statusText,
                activePowerText: Converter.POSITIVE_POWER_IN_KILO_WATT(manualPayload.power),
                activeTargetSocText: `${manualPayload.targetSoc} %`,
            });
        }
    }

    private applyActiveTaskState(
        fg: FormGroup,
        state: {
            hasActiveTask: boolean;
            activeTaskType: OneShotType | null;
            activeStatusText: string;
            activePowerText?: string;
            activeEndTimeText?: string;
            activeTargetSocText?: string;
        },
    ): void {
        this.setFormControlSafelyWithValue(fg, "hasActiveTask", state.hasActiveTask);
        this.setFormControlSafelyWithValue(fg, "activeTaskType", state.activeTaskType);
        this.setFormControlSafelyWithValue(fg, "activeStatusText", state.activeStatusText);
        this.setFormControlSafelyWithValue(fg, "activePowerText", state.activePowerText ?? "");
        this.setFormControlSafelyWithValue(fg, "activeEndTimeText", state.activeEndTimeText ?? "");
        this.setFormControlSafelyWithValue(fg, "activeTargetSocText", state.activeTargetSocText ?? "");
    }

    private findActiveOneShotTask(
        tasks: JsCalendar.Task<Record<string, unknown>>[],
    ): JsCalendar.Task<EssOneShotPayload> | null {
        return tasks.find(SharedEssOneShot.isOneShotTask) ?? null;
    }

    private resolveActiveSingleController(): EdgeConfig.Component | null {
        const cached = this.activeSingleController();
        if (cached != null) {
            return cached;
        }
        const config = this.service.currentEdge()?.getCurrentConfig();
        if (config == null) {
            return null;
        }
        return SharedEssModes.getActiveSingleController(config);
    }

    private getEssId(component: EdgeConfig.Component): string {
        return component.getPropertyFromComponent<string>("ess.id") ?? "ess0";
    }
}
