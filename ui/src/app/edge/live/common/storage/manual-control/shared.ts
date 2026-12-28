import { FormGroup } from "@angular/forms";
import { TranslateService } from "@ngx-translate/core";
import { format } from "date-fns";
import { JsCalendar } from "src/app/shared/components/schedule/js-calendar-task";
import { Converter } from "src/app/shared/components/shared/converter";
import { OeFormlyAdvancedFields, OeFormlyView } from "src/app/shared/components/shared/oe-formly-component";
import { ChannelAddress, Edge, EdgeConfig } from "src/app/shared/shared";
import { OeFormControl } from "src/app/shared/utils/form/form.utils";
import { JsonUtils } from "src/app/shared/utils/json/json-utils";
import { EssMode, SharedEssModes } from "../shared/ess-mode";

export type OneShotDirection = "CHARGE" | "DISCHARGE";
export type OneShotType = "MANUAL" | "SMART";

export type ManualOneShotPayload = {
    class: "ManualOneShot";
    direction: OneShotDirection;
    power: number;
    targetSoc: number;
};

export type SmartOneShotPayload = {
    class: "SmartOneShot";
    direction: OneShotDirection;
    targetSoc: number;
};

export type EssOneShotPayload = ManualOneShotPayload | SmartOneShotPayload;

export type TimeOfUseTariffState = {
    installed: boolean;
    chargeFromGridEnabled: boolean;
};

export type EssOneShotFormModel = {
    oneShotType: OneShotType;
    manualDirection: OneShotDirection;
    manualPower: number | null;
    smartEndTime: string;
    targetSoc: number | null;
    hasActiveTask: boolean;
    activeTaskType: OneShotType | null;
    activeStatusText: string;
    activePowerText: string;
    activeEndTimeText: string;
    activeTargetSocText: string;
    isEssChargeFromGridAllowed: boolean | null;
    isEssDischargeToGridAllowed: boolean | null;
};

export namespace SharedEssOneShot {
    export const MANUAL_TASK_TYPE = "ManualOneShot";
    export const SMART_TASK_TYPE = "SmartOneShot";
    export const DEFAULT_MANUAL_DURATION = "PT24H";
    export const DEFAULT_POWER_W = 3000;
    export const DEFAULT_TARGET_SOC = 100;
    export const DEFAULT_SMART_END_TIME = "07:00";
    export const MIN_EDGE_VERSION = "2026.12.2";
    export const CHANNEL_ID_META_IS_ESS_CHARGE_FROM_GRID_ALLOWED = "IsEssChargeFromGridAllowed";
    export const CHANNEL_ID_META_IS_ESS_DISCHARGE_TO_GRID_ALLOWED = "IsEssDischargeToGridAllowed";

    export function isSupportedEdgeVersion(edge: Edge): boolean {
        return edge.isVersionAtLeast(`${MIN_EDGE_VERSION}-SNAPSHOT`);
    }

    export function isManualOneShotTask(
        task: JsCalendar.Task<Record<string, unknown>>,
    ): task is JsCalendar.Task<ManualOneShotPayload> {
        const payload = task["openems.io:payload"];
        return (
            payload != null &&
            payload["class"] === MANUAL_TASK_TYPE &&
            (payload["direction"] === "CHARGE" || payload["direction"] === "DISCHARGE") &&
            typeof payload["power"] === "number" &&
            typeof payload["targetSoc"] === "number"
        );
    }

    export function isSmartOneShotTask(
        task: JsCalendar.Task<Record<string, unknown>>,
    ): task is JsCalendar.Task<SmartOneShotPayload> {
        const payload = task["openems.io:payload"];
        return (
            payload != null &&
            payload["class"] === SMART_TASK_TYPE &&
            (payload["direction"] === "CHARGE" || payload["direction"] === "DISCHARGE") &&
            typeof payload["targetSoc"] === "number"
        );
    }

    export function isOneShotTask(
        task: JsCalendar.Task<Record<string, unknown>>,
    ): task is JsCalendar.Task<EssOneShotPayload> {
        return isManualOneShotTask(task) || isSmartOneShotTask(task);
    }

    export function buildManualOneShotTask(
        direction: OneShotDirection,
        power: number,
        targetSoc: number,
        now: Date = new Date(),
    ): JsCalendar.Task<ManualOneShotPayload> {
        return {
            "@type": "Task",
            start: JsCalendar.Utils.formatIsoLocalDateTime(now)!,
            duration: DEFAULT_MANUAL_DURATION,
            recurrenceRules: [],
            "openems.io:payload": {
                class: MANUAL_TASK_TYPE,
                direction,
                power: Math.round(power),
                targetSoc: Math.round(targetSoc),
            },
        };
    }

    export function parseTimeOfDay(value: string | null | undefined): { hours: number; minutes: number } | null {
        if (typeof value !== "string") {
            return null;
        }
        const match = /(?:^|T)(\d{2}):(\d{2})/.exec(value.trim());
        if (match == null) {
            return null;
        }
        const hours = Number(match[1]);
        const minutes = Number(match[2]);
        if (hours < 0 || hours > 23 || minutes < 0 || minutes > 59) {
            return null;
        }
        return { hours, minutes };
    }

    export function buildSmartOneShotTask(
        endTimeValue: string,
        targetSoc: number,
        now: Date = new Date(),
    ): JsCalendar.Task<SmartOneShotPayload> | null {
        const parsed = parseTimeOfDay(endTimeValue);
        if (parsed == null) {
            return null;
        }

        const start = new Date(
            now.getFullYear(),
            now.getMonth(),
            now.getDate(),
            now.getHours(),
            now.getMinutes(),
            0,
            0,
        );
        const end = new Date(start.getTime());
        end.setHours(parsed.hours, parsed.minutes, 0, 0);
        if (end.getTime() <= start.getTime()) {
            end.setDate(end.getDate() + 1);
        }

        const isoDuration = JsCalendar.Utils.computeIsoDuration(start, end);
        const duration = "duration" in isoDuration ? isoDuration.duration : undefined;
        if (duration == null) {
            return null;
        }

        return {
            "@type": "Task",
            start: JsCalendar.Utils.formatIsoLocalDateTime(start)!,
            duration,
            recurrenceRules: [],
            "openems.io:payload": {
                class: SMART_TASK_TYPE,
                direction: "CHARGE",
                targetSoc: Math.round(targetSoc),
            },
        };
    }

    export function computeSmartTaskEndTimeText(task: JsCalendar.Task<SmartOneShotPayload>): string {
        const endIso = JsCalendar.Utils.calculateEndTimeFromDuration(task.start, task.duration ?? null);
        if (endIso == null) {
            return "";
        }
        const endDate = new Date(endIso);
        return Number.isNaN(endDate.getTime()) ? "" : format(endDate, "HH:mm");
    }

    function parseTaskList(
        tasksOrJson: JsCalendar.Task<Record<string, unknown>>[] | string | null | undefined,
    ): JsCalendar.Task<Record<string, unknown>>[] | null {
        const parsed: unknown = typeof tasksOrJson === "string" ? JsonUtils.safeJsonParse(tasksOrJson) : tasksOrJson;
        if (!Array.isArray(parsed)) {
            return null;
        }
        return parsed.filter(
            (item): item is JsCalendar.Task<Record<string, unknown>> => item != null && typeof item === "object",
        );
    }

    export function getActiveOneShotStatusText(
        translate: TranslateService,
        tasksOrJson: JsCalendar.Task<Record<string, unknown>>[] | string | null | undefined,
    ): string | null {
        const tasks = parseTaskList(tasksOrJson);
        if (tasks == null) {
            return null;
        }
        const manualTask = tasks.find(isManualOneShotTask);
        if (manualTask?.["openems.io:payload"] != null) {
            const { direction, targetSoc, power } = manualTask["openems.io:payload"];
            const params = { targetSoc, power: Converter.POSITIVE_POWER_IN_KILO_WATT(power) };
            return direction === "CHARGE"
                ? translate.instant("STORAGE_MANUAL_CONTROL.ACTIVE_MANUAL_CHARGE_SUMMARY", params)
                : translate.instant("STORAGE_MANUAL_CONTROL.ACTIVE_MANUAL_DISCHARGE_SUMMARY", params);
        }
        const smartTask = tasks.find(isSmartOneShotTask);
        if (smartTask?.["openems.io:payload"] != null) {
            const endTime = computeSmartTaskEndTimeText(smartTask);
            return endTime !== ""
                ? translate.instant("STORAGE_MANUAL_CONTROL.ACTIVE_SMART_SUMMARY", {
                      targetSoc: smartTask["openems.io:payload"].targetSoc,
                      endTime,
                  })
                : null;
        }
        return null;
    }

    export function getTimeOfUseTariffState(
        config: EdgeConfig | null | undefined,
        essId: string,
    ): TimeOfUseTariffState {
        const notInstalled: TimeOfUseTariffState = { installed: false, chargeFromGridEnabled: false };
        if (config == null) {
            return notInstalled;
        }
        const timeOfUse = config
            .getEnabledComponentsByFactory("Controller.Ess.Time-Of-Use-Tariff")
            .find((c) => (c.getPropertyFromComponent<string>("ess.id") ?? "ess0") === essId);
        if (timeOfUse == null) {
            return notInstalled;
        }
        const mode = timeOfUse.getPropertyFromComponent<string>("mode");
        const controlMode = timeOfUse.getPropertyFromComponent<string>("controlMode");
        return {
            installed: true,
            chargeFromGridEnabled: mode !== "OFF" && controlMode === "CHARGE_CONSUMPTION",
        };
    }

    export function getPowerChannelId(config: EdgeConfig | null | undefined, essId: string): string {
        if (config == null) {
            return "ActivePower";
        }
        const isHybridEss = config.hasComponentNature("io.openems.edge.ess.api.HybridEss", essId);
        return isHybridEss ? "DcDischargePower" : "ActivePower";
    }

    export function formatCurrentPower(translate: TranslateService, raw: number | string | null): string {
        return Converter.IF_NUMBER(raw, (value) => {
            const formatted = Converter.POSITIVE_POWER_IN_KILO_WATT(value);
            if (value < 0) {
                return `${formatted} (${translate.instant("GENERAL.CHARGE")})`;
            }
            if (value > 0) {
                return `${formatted} (${translate.instant("GENERAL.DISCHARGE")})`;
            }
            return formatted;
        });
    }

    export function formatActiveStatusText(
        translate: TranslateService,
        activeTask: JsCalendar.Task<EssOneShotPayload>,
        actualMode: number | null,
    ): string {
        const payload = activeTask["openems.io:payload"];
        if (payload == null) {
            return translate.instant("GENERAL.OFF");
        }

        let baseText: string;
        let expectedMode: EssMode | null = null;
        if (isSmartOneShotTask(activeTask)) {
            baseText = translate.instant("STORAGE_MANUAL_CONTROL.SMART_CHARGE");
        } else {
            baseText =
                payload.direction === "CHARGE"
                    ? translate.instant("STORAGE.ESS_SINGLE.MODES.FORCE_CHARGE")
                    : translate.instant("STORAGE.ESS_SINGLE.MODES.FORCE_DISCHARGE");
            expectedMode = payload.direction === "CHARGE" ? EssMode.ForceCharge : EssMode.ForceDischarge;
        }

        if (actualMode == null || actualMode === EssMode.Undefined || actualMode === expectedMode) {
            return baseText;
        }

        const actualModeLabel = SharedEssModes.createModeLabelConverter(translate)(actualMode);
        return `${baseText} (${actualModeLabel})`;
    }

    export function getChannelAddresses(
        essId: string,
        config?: EdgeConfig | null,
        singleControllerId?: string | null,
    ): ChannelAddress[] {
        const channels: ChannelAddress[] = [
            new ChannelAddress(essId, "Soc"),
            new ChannelAddress(essId, getPowerChannelId(config, essId)),
            new ChannelAddress("_meta", CHANNEL_ID_META_IS_ESS_CHARGE_FROM_GRID_ALLOWED),
            new ChannelAddress("_meta", CHANNEL_ID_META_IS_ESS_DISCHARGE_TO_GRID_ALLOWED),
        ];
        if (singleControllerId != null) {
            channels.push(new ChannelAddress(singleControllerId, "ActualMode"));
        }
        return channels;
    }

    export function getFormGroup(): FormGroup {
        return new FormGroup({
            oneShotType: new OeFormControl<OneShotType>("MANUAL").setIgnore(true),
            manualDirection: new OeFormControl<OneShotDirection>("CHARGE").setIgnore(true),
            manualPower: new OeFormControl<number | null>(DEFAULT_POWER_W).setIgnore(true),
            smartEndTime: new OeFormControl<string>(DEFAULT_SMART_END_TIME).setIgnore(true),
            targetSoc: new OeFormControl<number | null>(DEFAULT_TARGET_SOC).setIgnore(true),
            hasActiveTask: new OeFormControl<boolean>(false).setIgnore(true),
            activeTaskType: new OeFormControl<OneShotType | null>(null).setIgnore(true),
            activeStatusText: new OeFormControl<string>("").setIgnore(true),
            activePowerText: new OeFormControl<string>("").setIgnore(true),
            activeEndTimeText: new OeFormControl<string>("").setIgnore(true),
            activeTargetSocText: new OeFormControl<string>("").setIgnore(true),
            isEssChargeFromGridAllowed: new OeFormControl<boolean | null>(null).setIgnore(true),
            isEssDischargeToGridAllowed: new OeFormControl<boolean | null>(null).setIgnore(true),
        });
    }

    export function getFormlyView(
        translate: TranslateService,
        component: EdgeConfig.Component,
        edge: Edge,
        essId: string,
        unit: string,
        callbacks: {
            onStart: () => void;
            onCancel: () => void;
            navigateToGridSettings: () => void;
            navigateToStorageSettings: () => void;
        },
    ): OeFormlyView<EssOneShotFormModel> {
        const config = edge.getCurrentConfig();
        const timeOfUseState = getTimeOfUseTariffState(config, essId);
        const powerChannelId = getPowerChannelId(config, essId);

        const hideWhenNoActiveTask = (el: EssOneShotFormModel): boolean => el.hasActiveTask !== true;
        const hideWhenActiveTask = (el: EssOneShotFormModel): boolean => el.hasActiveTask === true;
        const hideWhenNotManual = (el: EssOneShotFormModel): boolean =>
            el.hasActiveTask === true || el.oneShotType !== "MANUAL";
        const hideWhenNotSmart = (el: EssOneShotFormModel): boolean =>
            el.hasActiveTask === true || el.oneShotType !== "SMART";
        const isChargeGridBlocked = (el: EssOneShotFormModel): boolean =>
            (el.oneShotType === "SMART" || el.manualDirection === "CHARGE") && el.isEssChargeFromGridAllowed === false;
        const isDischargeGridBlocked = (el: EssOneShotFormModel): boolean =>
            el.oneShotType === "MANUAL" &&
            el.manualDirection === "DISCHARGE" &&
            el.isEssDischargeToGridAllowed === false;
        const isSmartTariffBlocked = (el: EssOneShotFormModel): boolean =>
            el.oneShotType === "SMART" && timeOfUseState.chargeFromGridEnabled === false;
        const isStartBlocked = (el: EssOneShotFormModel): boolean =>
            isChargeGridBlocked(el) || isDischargeGridBlocked(el) || isSmartTariffBlocked(el);
        const labelStyle = { name: { fontWeight: "600", fontSize: "medium" } };
        const warningCard = (
            text: string,
            linkText: string,
            callback: () => void,
            hide: (el: EssOneShotFormModel) => boolean,
        ) => ({
            type: "card-line" as const,
            text,
            link: { text: linkText, callback },
            icon: { name: "oe-info", color: "primary" as const, size: "large" as const },
            componentWrapperCssClass: "ion-margin-top",
            hide,
        });

        return {
            title: translate.instant("STORAGE.FIX_ACTIVE_POWER.TITLE"),
            lines: [
                OeFormlyAdvancedFields.SECTION_TITLE_LINE(translate.instant("GENERAL.STATE")),
                {
                    type: "value-from-form-control-line",
                    name: translate.instant("GENERAL.MODE"),
                    controlName: "activeStatusText",
                },
                {
                    type: "channel-line",
                    name: translate.instant("STORAGE_MANUAL_CONTROL.CURRENT_POWER"),
                    channel: new ChannelAddress(essId, powerChannelId).toString(),
                    converter: (value) => formatCurrentPower(translate, value),
                    hide: hideWhenNoActiveTask,
                },
                {
                    type: "value-from-form-control-line",
                    name: translate.instant("STORAGE_MANUAL_CONTROL.TARGET_POWER"),
                    controlName: "activePowerText",
                    hide: (el) => el.hasActiveTask !== true || el.activeTaskType !== "MANUAL",
                },
                {
                    type: "value-from-form-control-line",
                    name: translate.instant("STORAGE_MANUAL_CONTROL.END_TIME"),
                    controlName: "activeEndTimeText",
                    hide: (el) => el.hasActiveTask !== true || el.activeTaskType !== "SMART",
                },
                {
                    type: "channel-line",
                    name: translate.instant("GENERAL.SOC"),
                    channel: new ChannelAddress(essId, "Soc").toString(),
                    converter: Converter.TO_PERCENT,
                },
                {
                    type: "value-from-form-control-line",
                    name: translate.instant("GENERAL.TARGET_SOC"),
                    controlName: "activeTargetSocText",
                    hide: hideWhenNoActiveTask,
                },
                {
                    type: "button-from-form-control-line",
                    name: "",
                    button: {
                        name: translate.instant("STORAGE_MANUAL_CONTROL.STOP"),
                        value: "cancel",
                        icon: {
                            name: "stop-circle-outline",
                            color: "danger",
                            size: "medium",
                        },
                        callback: callbacks.onCancel,
                        disabled: false,
                    },
                    hide: hideWhenNoActiveTask,
                },
                {
                    type: "horizontal-line",
                    hide: hideWhenActiveTask,
                },
                {
                    ...OeFormlyAdvancedFields.SECTION_TITLE_LINE(
                        translate.instant("STORAGE_MANUAL_CONTROL.CONTROL_TYPE"),
                    ),
                    hide: hideWhenActiveTask,
                },
                ...(timeOfUseState.installed === true
                    ? [
                          {
                              type: "buttons-from-form-control-line" as const,
                              controlName: "oneShotType",
                              buttons: [
                                  {
                                      name: translate.instant("STORAGE_MANUAL_CONTROL.TYPE_MANUAL"),
                                      value: "MANUAL",
                                  },
                                  {
                                      name: translate.instant("STORAGE_MANUAL_CONTROL.TYPE_SMART"),
                                      value: "SMART",
                                  },
                              ],
                              hide: hideWhenActiveTask,
                          },
                      ]
                    : []),
                {
                    type: "info-line",
                    html: translate.instant("STORAGE_MANUAL_CONTROL.MANUAL_INFO"),
                    lineStyle: "color: var(--ion-text-color-secondary);",
                    componentWrapperCssClass: "ion-margin-top",
                    hide: hideWhenNotManual,
                },
                ...(timeOfUseState.installed === true
                    ? [
                          {
                              type: "info-line" as const,
                              html: translate.instant("STORAGE_MANUAL_CONTROL.SMART_INFO"),
                              lineStyle: "color: var(--ion-text-color-secondary);",
                              componentWrapperCssClass: "ion-margin-top",
                              hide: hideWhenNotSmart,
                          },
                      ]
                    : []),
                {
                    type: "select-line",
                    name: translate.instant("GENERAL.MODE"),
                    controlName: "manualDirection",
                    style: labelStyle,
                    options: [
                        {
                            name: translate.instant("GENERAL.CHARGE"),
                            value: "CHARGE",
                        },
                        {
                            name: translate.instant("GENERAL.DISCHARGE"),
                            value: "DISCHARGE",
                        },
                    ],
                    hide: hideWhenNotManual,
                },
                {
                    type: "input-line",
                    name: translate.instant("GENERAL.POWER"),
                    controlName: "manualPower",
                    style: labelStyle,
                    properties: {
                        unit,
                    },
                    hide: hideWhenNotManual,
                },
                {
                    type: "info-line",
                    html: translate.instant("STORAGE_MANUAL_CONTROL.POWER_LIMIT_INFO"),
                    lineStyle: "color: var(--ion-text-color-secondary);",
                    hide: hideWhenNotManual,
                },
                {
                    type: "time-line",
                    name: translate.instant("STORAGE_MANUAL_CONTROL.END_TIME"),
                    controlName: "smartEndTime",
                    style: labelStyle,
                    minuteValues: "0,15,30,45",
                    hide: hideWhenNotSmart,
                },
                {
                    type: "value-from-form-control-line",
                    name: translate.instant("GENERAL.TARGET_SOC"),
                    controlName: "targetSoc",
                    style: labelStyle,
                    componentWrapperCssClass: "ion-margin-top",
                    converter: Converter.STATE_IN_PERCENT,
                    hide: hideWhenActiveTask,
                },
                {
                    type: "range-button-from-form-control-line",
                    controlName: "targetSoc",
                    properties: {
                        tickMin: 0,
                        tickMax: 100,
                        step: 1,
                        tickFormatter: (val) => Converter.STATE_IN_PERCENT(val),
                        pinFormatter: (val) => Converter.STATE_IN_PERCENT(val),
                    },
                    hide: hideWhenActiveTask,
                },
                warningCard(
                    translate.instant("EDGE.INDEX.GRID.CHARGE_ONCE_GRID_PERMISSION_REQUIRED"),
                    translate.instant("EDGE.INDEX.GRID.SETTINGS_LINK"),
                    callbacks.navigateToGridSettings,
                    (el) => el.hasActiveTask === true || !isChargeGridBlocked(el),
                ),
                warningCard(
                    translate.instant("EDGE.INDEX.GRID.DISCHARGE_ONCE_GRID_PERMISSION_REQUIRED"),
                    translate.instant("EDGE.INDEX.GRID.SETTINGS_LINK"),
                    callbacks.navigateToGridSettings,
                    (el) => el.hasActiveTask === true || !isDischargeGridBlocked(el),
                ),
                warningCard(
                    translate.instant("STORAGE_MANUAL_CONTROL.SMART_TARIFF_REQUIRED"),
                    translate.instant("STORAGE_MANUAL_CONTROL.STORAGE_SETTINGS_LINK"),
                    callbacks.navigateToStorageSettings,
                    (el) => el.hasActiveTask === true || isChargeGridBlocked(el) || !isSmartTariffBlocked(el),
                ),
                {
                    type: "button-from-form-control-line",
                    name: "",
                    componentWrapperCssClass: "ion-margin-top",
                    button: {
                        name: translate.instant("STORAGE_MANUAL_CONTROL.START"),
                        value: "start",
                        icon: {
                            name: "play-outline",
                            color: "success",
                            size: "medium",
                        },
                        callback: callbacks.onStart,
                        disabled: isStartBlocked,
                    },
                    hide: hideWhenActiveTask,
                },
            ],
            component,
            edge,
        };
    }
}
