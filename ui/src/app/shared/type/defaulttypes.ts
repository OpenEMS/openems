import { TranslateService } from "@ngx-translate/core";
import { differenceInDays, endOfMonth, endOfYear, format, getDay, getMonth, getYear, isSameDay, isSameMonth, isSameYear, startOfMonth, startOfYear, subDays, } from "date-fns";

import { QueryHistoricTimeseriesEnergyResponse } from "../jsonrpc/response/queryHistoricTimeseriesEnergyResponse";
import { ChannelAddress, Service } from "../shared";
import { StringUtils } from "../utils/string/string.utils";
import { TRange } from "./utility";

export namespace DefaultTypes {
    export type Backend = "OpenEMS Backend" | "OpenEMS Edge";

    export interface ChannelAddresses {
        [componentId: string]: string[];
    }

    export type ManualOnOff = "MANUAL_ON" | "MANUAL_OFF";

    /**
     * CurrentData Summary
     *
     * Ratio is [-1,1]
     */
    export interface Summary {
        system: {
            // the balance sheet total power of all power that enters the the system (production, discharge, buy-from-grid), respectively leaves the system (consumption, charge, sell-to-grid)
            totalPower: number;
            // autarchy in percent
            autarchy: number;
            // self consumption in percent
            selfConsumption: number | null;
            // state 0: Ok, 1: Info, 2: Warning, 3: Fault
            state: number;
        };
        storage: {
            soc: number;
            activePowerL1: number;
            activePowerL2: number;
            activePowerL3: number;
            effectiveActivePowerL1: number;
            effectiveActivePowerL2: number;
            effectiveActivePowerL3: number;
            chargeActivePower: number;
            chargeActivePowerAc: number;
            chargeActivePowerDc: number;
            maxChargeActivePower?: number;
            dischargeActivePower: number;
            dischargeActivePowerAc: number;
            dischargeActivePowerDc: number;
            maxDischargeActivePower?: number;
            powerRatio: number;
            maxApparentPower: number;
            effectivePower: number;
            effectiveChargePower: number;
            effectiveDischargePower: number;
        };
        production: {
            powerRatio: number;
            hasDC: boolean;
            activePower: number; // sum of activePowerAC and activePowerDC
            activePowerAc: number;
            activePowerAcL1: number;
            activePowerAcL2: number;
            activePowerAcL3: number;
            activePowerDc: number;
            maxActivePower: number;
        };
        grid: {
            powerRatio: number;
            activePowerL1: number;
            activePowerL2: number;
            activePowerL3: number;
            buyActivePower: number;
            maxBuyActivePower: number;
            sellActivePower: number;
            sellActivePowerL1: number;
            sellActivePowerL2: number;
            sellActivePowerL3: number;
            maxSellActivePower: number;
            gridMode: number;
            restrictionMode: number;
            gridBuyPrice: number;
        };
        consumption: {
            powerRatio: number;
            activePower: number;
            activePowerL1: number;
            activePowerL2: number;
            activePowerL3: number;
        };
    }

    export type NotificationType = "success" | "error" | "warning" | "info";

    export interface Notification {
        type: NotificationType;
        message: string;
        code?: number;
        params?: string[];
    }

    export enum PeriodString {
        DAY = "day",
        WEEK = "week",
        MONTH = "month",
        YEAR = "year",
        TOTAL = "total",
        CUSTOM = "custom",
    }

    /** Values of {@link DefaultTypes.PeriodString} */
    export type PeriodStringValues = Exclude<`${DefaultTypes.PeriodString}`, "custom">;

    export namespace History {
        export enum YAxisType {
            PERCENTAGE,
            ENERGY,
        }
        export type InputChannel = {
            /** Must be unique, is used as identifier in {@link ChartData.input} */
            name: string;
            powerChannel: ChannelAddress;
            energyChannel?: ChannelAddress;

            /** Choose between predefined converters */
            converter?: (value: number) => number | null;
        };
        export type DisplayValues = {
            name: string;
            /** Suffix to the name */
            nameSuffix?: (energyValues: QueryHistoricTimeseriesEnergyResponse) => number | string | null;
            /** Convert the values to be displayed in Chart */
            converter: () => number[];
            /** If dataset should be hidden on Init */
            hiddenOnInit?: boolean;
            /** Default: true, stroke through label for hidden dataset */
            noStrokeThroughLegendIfHidden?: boolean;
            /** Color in rgb-Format */
            color: string;
            /** The stack for barChart */
            stack?: number;
        };

        export type ChannelData = {
            [name: string]: number[];
        };

        export type ChartData = {
            /** Input Channels that need to be queried from the database */
            input: InputChannel[];
            /** Output Channels that will be shown in the chart */
            output: (data: ChannelData) => DisplayValues[];
            tooltip: {
                /** Format of Number displayed */
                formatNumber: string;
                afterTitle?: string;
            };
            /** Name to be displayed on the left y-axis, also the unit to be displayed in tooltips and legend */
            unit: YAxisType;
        };
    }

    export class HistoryPeriod {
        constructor(
            public from: Date = new Date(),
            public to: Date = new Date(),
        ) {}

        /**
         * Returns a translated weekday name.
         *
         * @param translate The TranslateService
         * @param date The Date
         */
        private static getTranslatedDayString(translate: TranslateService, date: Date): string {
            switch (getDay(date)) {
                case 0:
                    return translate.instant("GENERAL.WEEK.SUNDAY");
                case 1:
                    return translate.instant("GENERAL.WEEK.MONDAY");
                case 2:
                    return translate.instant("GENERAL.WEEK.TUESDAY");
                case 3:
                    return translate.instant("GENERAL.WEEK.WEDNESDAY");
                case 4:
                    return translate.instant("GENERAL.WEEK.THURSDAY");
                case 5:
                    return translate.instant("GENERAL.WEEK.FRIDAY");
                case 6:
                    return translate.instant("GENERAL.WEEK.SATURDAY");
                default:
                    throw new Error(`Invalid weekday index: ${getDay(date)}`);
            }
        }

        /**
         * Returns a translated month name.
         *
         * @param translate The TranslateService
         * @param date The Date
         */
        private static getTranslatedMonthString(translate: TranslateService, date: Date): string {
            switch (getMonth(date) + 1) {
                case 1:
                    return translate.instant("GENERAL.MONTH.JANUARY");
                case 2:
                    return translate.instant("GENERAL.MONTH.FEBRUARY");
                case 3:
                    return translate.instant("GENERAL.MONTH.MARCH");
                case 4:
                    return translate.instant("GENERAL.MONTH.APRIL");
                case 5:
                    return translate.instant("GENERAL.MONTH.MAY");
                case 6:
                    return translate.instant("GENERAL.MONTH.JUNE");
                case 7:
                    return translate.instant("GENERAL.MONTH.JULY");
                case 8:
                    return translate.instant("GENERAL.MONTH.AUGUST");
                case 9:
                    return translate.instant("GENERAL.MONTH.SEPTEMBER");
                case 10:
                    return translate.instant("GENERAL.MONTH.OCTOBER");
                case 11:
                    return translate.instant("GENERAL.MONTH.NOVEMBER");
                case 12:
                    return translate.instant("GENERAL.MONTH.DECEMBER");
                default:
                    throw new Error(`Invalid month index: ${getMonth(date) + 1}`);
            }
        }

        public getText(translate: TranslateService, service: Service): string {
            if (service.periodString === DefaultTypes.PeriodString.TOTAL) {
                return translate.instant("EDGE.HISTORY.TOTAL");
            }

            if (isSameDay(this.from, this.to)) {
                if (isSameDay(this.from, new Date())) {
                    // Selected TODAY
                    return (
                        translate.instant("EDGE.HISTORY.TODAY") +
                        ", " +
                        format(new Date(), translate.instant("GENERAL.DATE_FORMAT"))
                    );
                } else if (isSameDay(this.from, subDays(new Date(), 1))) {
                    // Selected YESTERDAY
                    return (
                        translate.instant("EDGE.HISTORY.YESTERDAY") +
                        ", " +
                        format(this.from, translate.instant("GENERAL.DATE_FORMAT"))
                    );
                } else {
                    // Selected one single day
                    return (
                        HistoryPeriod.getTranslatedDayString(translate, this.from) +
                        ", " +
                        translate.instant("EDGE.HISTORY.SELECTED_DAY", {
                            value: format(this.from, translate.instant("GENERAL.DATE_FORMAT")),
                        })
                    );
                }
            } else if (
                isSameMonth(this.from, this.to) &&
                isSameDay(this.from, startOfMonth(this.from)) &&
                isSameDay(this.to, endOfMonth(this.to))
            ) {
                // Selected one month
                return HistoryPeriod.getTranslatedMonthString(translate, this.from) + " " + getYear(this.from);
            }
            // Selected one year
            else if (
                isSameYear(this.from, this.to) &&
                isSameDay(this.from, startOfYear(this.from)) &&
                isSameDay(this.to, endOfYear(this.to))
            ) {
                return getYear(this.from).toString();
            } else {
                return translate.instant("GENERAL.PERIOD_FROM_TO", {
                    value1: format(this.from, translate.instant("GENERAL.DATE_FORMAT")),
                    value2: format(this.to, translate.instant("GENERAL.DATE_FORMAT")),
                });
            }
        }

        /**
         * Checks if current period is week or day
         *
         * @returns True if period is week or day, false if not
         */
        public isWeekOrDay(): boolean {
            return Math.abs(differenceInDays(this.to, this.from)) <= 6;
        }
    }
}

export type RGBValue = TRange<256>; // 0 to 255

export class RGBColor<T extends RGBValue = RGBValue> {
    private static INVALID_RGB_VALUES_ERROR = "All values need to be valid";
    private readonly red: T;
    private readonly green: T;
    private readonly blue: T;

    constructor(red: T, green: T, blue: T) {
        this.red = red;
        this.green = green;
        this.blue = blue;
    }

    /**
     * Parses a string into a rgbColor
     *
     * @param rgbString The rgb or rgba string
     * @returns The rgb color
     */
    public static fromString(rgbString: string | null): RGBColor {
        const subStr: string | null = StringUtils.getSubstringInBetween("(", ")", rgbString);
        if (!subStr) {
            throw new Error(RGBColor.INVALID_RGB_VALUES_ERROR);
        }

        const rgb: string[] = subStr.split(",").map((el) => el.trim());
        const red = Number.parseInt(rgb[0], 10);
        const green = Number.parseInt(rgb[1], 10);
        const blue = Number.parseInt(rgb[2], 10);

        if (
            Number.isNaN(red) ||
            Number.isNaN(green) ||
            Number.isNaN(blue) ||
            red < 0 ||
            red > 255 ||
            green < 0 ||
            green > 255 ||
            blue < 0 ||
            blue > 255
        ) {
            throw new Error(RGBColor.INVALID_RGB_VALUES_ERROR);
        }

        return new RGBColor(red as RGBValue, green as RGBValue, blue as RGBValue);
    }

    /**
     * Converts a rgb string into rgba string
     *
     * @param opacity The opacity to use for rgba
     * @param color The original color
     * @returns The new rgba string
     */
    public static rgbStringToRgba(opacity: number, color: string): string {
        const rgbColor = RGBColor.fromString(color);
        return "rgba(" + [rgbColor.red, rgbColor.green, rgbColor.blue, opacity].join(",") + ")";
    }

    /**
     * Converts the rgb color to a rgb string
     *
     * @returns The rgb color as string
     */
    public toString(): string {
        if (this.red == null || this.green == null || this.blue == null) {
            throw new Error(RGBColor.INVALID_RGB_VALUES_ERROR);
        }
        return `rgb(${this.red},${this.green},${this.blue})`;
    }

    /**
     * Converts the Rgb color to a rgba string
     *
     * @param opacity The opacity for the new rgba string
     * @returns A rgba string
     */
    public toRgba(opacity: number | null): string {
        if (opacity == null) {
            throw new Error(RGBColor.INVALID_RGB_VALUES_ERROR);
        }
        return `rgba(${this.red},${this.green},${this.blue},${opacity})`;
    }
}
