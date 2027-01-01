import { TranslateService } from "@ngx-translate/core";
import { ChartConstants } from "src/app/shared/components/chart/chart.constants";
import { MetaComponent } from "src/app/shared/components/edge/config-components/meta/meta";
import type { EdgeConfig } from "src/app/shared/components/edge/edgeconfig";

export enum EssMode {
    Undefined = -1,
    Zero = 0,
    GridBuyLimit = 1,
    GridSellLimit = 2,
    EmergencyCapacityReserve = 3,
    FuseProtection = 4,
    Balancing = 10,
    DelayDischarge = 20,
    ChargeFromGrid25 = 24,
    ChargeFromGrid50 = 25,
    ChargeFromGrid75 = 26,
    ChargeFromGrid100 = 27,
    DelayCharge = 30,
    DischargeConsumption = 31,
    DischargeToGrid = 34,
    LimitCharge = 40,
    ForceCharge = 50,
    ForceDischarge = 51,
}

export type EssModeSource =
    | { type: "single-controller"; component: EdgeConfig.Component }
    | { type: "time-of-use-tariff"; component: EdgeConfig.Component };

export namespace SharedEssModes {
    export function getActiveSingleController(config: EdgeConfig | null): EdgeConfig.Component | null {
        if (config == null || new MetaComponent(config).isBeta() !== true) {
            return null;
        }
        return config.getFirstEnabledComponentByFactory("Ess.Controller.Single");
    }

    export function getSource(config: EdgeConfig): EssModeSource | null {
        const singleController = getActiveSingleController(config);
        if (singleController != null) {
            return { type: "single-controller", component: singleController };
        }
        const timeOfUseController = config.getFirstEnabledComponentByFactory("Controller.Ess.Time-Of-Use-Tariff");
        return timeOfUseController == null ? null : { type: "time-of-use-tariff", component: timeOfUseController };
    }

    export function isChargeFromGridMode(value: number | null): boolean {
        return [
            EssMode.ChargeFromGrid25,
            EssMode.ChargeFromGrid50,
            EssMode.ChargeFromGrid75,
            EssMode.ChargeFromGrid100,
        ].some((mode) => mode === value);
    }

    export type ModeDefinition = {
        label: string;
        color: string;
    };

    export function getModeDefinitions(translate: TranslateService): Record<EssMode, ModeDefinition> {
        const colors = ChartConstants.Colors;
        const chargeFromGrid: ModeDefinition = {
            label: translate.instant("STORAGE.ESS_SINGLE.MODES.CHARGE_FROM_GRID"),
            color: colors.ESS_MODE_CHARGE_FROM_GRID,
        };
        return {
            [EssMode.Undefined]: {
                label: translate.instant("STORAGE.ESS_SINGLE.MODES.UNDEFINED"),
                color: colors.GREY,
            },
            [EssMode.Zero]: {
                label: translate.instant("STORAGE.ESS_SINGLE.MODES.ZERO"),
                color: colors.GREY,
            },
            [EssMode.GridBuyLimit]: {
                label: translate.instant("STORAGE.ESS_SINGLE.MODES.GRID_BUY_LIMIT"),
                color: colors.ESS_MODE_GRID_BUY_LIMIT,
            },
            [EssMode.GridSellLimit]: {
                label: translate.instant("STORAGE.ESS_SINGLE.MODES.GRID_SELL_LIMIT"),
                color: colors.ESS_MODE_GRID_SELL_LIMIT,
            },
            [EssMode.EmergencyCapacityReserve]: {
                label: translate.instant("STORAGE.ESS_SINGLE.MODES.EMERGENCY_CAPACITY_RESERVE"),
                color: colors.ESS_MODE_EMERGENCY_CAPACITY_RESERVE,
            },
            [EssMode.FuseProtection]: {
                label: translate.instant("STORAGE.ESS_SINGLE.MODES.FUSE_PROTECTION"),
                color: colors.ESS_MODE_FUSE_PROTECTION,
            },
            [EssMode.Balancing]: {
                label: translate.instant("STORAGE.ESS_SINGLE.MODES.BALANCING"),
                color: colors.ESS_MODE_BALANCING,
            },
            [EssMode.DelayDischarge]: {
                label: translate.instant("STORAGE.ESS_SINGLE.MODES.DELAY_DISCHARGE"),
                color: colors.ESS_MODE_DELAY_DISCHARGE,
            },
            [EssMode.ChargeFromGrid25]: chargeFromGrid,
            [EssMode.ChargeFromGrid50]: chargeFromGrid,
            [EssMode.ChargeFromGrid75]: chargeFromGrid,
            [EssMode.ChargeFromGrid100]: chargeFromGrid,
            [EssMode.DelayCharge]: {
                label: translate.instant("STORAGE.ESS_SINGLE.MODES.DELAY_CHARGE"),
                color: colors.ESS_MODE_DELAY_CHARGE,
            },
            [EssMode.DischargeConsumption]: {
                label: translate.instant("STORAGE.ESS_SINGLE.MODES.DISCHARGE_CONSUMPTION"),
                color: colors.ESS_MODE_DISCHARGE_CONSUMPTION,
            },
            [EssMode.DischargeToGrid]: {
                label: translate.instant("STORAGE.ESS_SINGLE.MODES.DISCHARGE_TO_GRID"),
                color: colors.ESS_MODE_DISCHARGE_TO_GRID,
            },
            [EssMode.LimitCharge]: {
                label: translate.instant("STORAGE.ESS_SINGLE.MODES.LIMIT_CHARGE"),
                color: colors.ESS_MODE_LIMIT_CHARGE,
            },
            [EssMode.ForceCharge]: {
                label: translate.instant("STORAGE.ESS_SINGLE.MODES.FORCE_CHARGE"),
                color: colors.ESS_MODE_CHARGE_FROM_GRID,
            },
            [EssMode.ForceDischarge]: {
                label: translate.instant("STORAGE.ESS_SINGLE.MODES.FORCE_DISCHARGE"),
                color: colors.ESS_MODE_DISCHARGE_TO_GRID,
            },
        };
    }

    export function createModeLabelConverter(translate: TranslateService): (value: number | null) => string {
        const definitions = getModeDefinitions(translate);
        return (value) => {
            if (value == null) {
                return definitions[EssMode.Undefined].label;
            }
            return definitions[value as EssMode]?.label ?? definitions[EssMode.Undefined].label;
        };
    }
}
