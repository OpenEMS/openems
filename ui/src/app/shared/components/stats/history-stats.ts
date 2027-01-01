import { ChangeDetectionStrategy, Component, inject, Injector, input } from "@angular/core";
import { toObservable, toSignal } from "@angular/core/rxjs-interop";
import { TranslateService } from "@ngx-translate/core";
import { isSameDay } from "date-fns";
import { combineLatest, from, switchMap } from "rxjs";
import { EnergyScheduler } from "../../components/edge/config-components/energy/energy";
import { GetSchedule } from "../../components/edge/config-components/energy/getSchedule";
import { JsonRpcUtils } from "../../jsonrpc/jsonrpcutils";
import { QueryHistoricTimeseriesEnergyRequest } from "../../jsonrpc/request/queryHistoricTimeseriesEnergyRequest";
import { QueryHistoricTimeseriesEnergyResponse } from "../../jsonrpc/response/queryHistoricTimeseriesEnergyResponse";
import { ChannelAddress, Edge, EdgeConfig, Service, Websocket } from "../../shared";
import { DefaultTypes } from "../../type/defaulttypes";
import { Formatter } from "../shared/formatter";
import { secondsToDurationParts, Stat, StatPart, StatsComponent, Unit } from "./stats";

export type HistoryStatChannel = {
    name: string;
    address: ChannelAddress;
    format?: (value: number | null) => number | string | StatPart[] | null;
    unit?: Unit;
    digitsInfo?: string;
    hideWhenZero?: boolean;
    accentColor?: string;
};

export type TodayTomorrowOrTotalStatsOptions = {
    injector: Injector;
    service: Service;
    translate: TranslateService;
    websocket: Websocket;
    edge: Edge;
    config: EdgeConfig;
    energySource: Parameters<GetSchedule.Response["calculateEnergyFromPower"]>[1];
    totalEnergyChannel: ChannelAddress | null;
    accentColor?: string;
    badgeTextColor?: string;
};

@Component({
    selector: "oe-history-stats",
    standalone: true,
    changeDetection: ChangeDetectionStrategy.OnPush,
    imports: [StatsComponent],
    template: `@if (stats().length > 0) {
        <oe-stats-line [stats]="stats()"></oe-stats-line>
    }`,
})
export class HistoryStatsComponent {
    public readonly channels = input.required<HistoryStatChannel[]>();
    public readonly accentColor = input<string>();

    private readonly service = inject(Service);
    private readonly stats = toSignal(
        combineLatest([toObservable(this.channels), this.service.historyPeriod, toObservable(this.accentColor)]).pipe(
            switchMap(([channels, period, accentColor]) =>
                from(HistoryStatsComponent.loadStats(this.service, channels, period, accentColor)),
            ),
        ),
        { initialValue: [] as Stat[] },
    );

    public static async loadStats(
        service: Service,
        channels: HistoryStatChannel[],
        period: DefaultTypes.HistoryPeriod,
        defaultAccentColor?: string,
    ): Promise<Stat[]> {
        if (channels.length === 0) {
            return [];
        }

        const edge = service.currentEdge();
        if (edge == null) {
            return [];
        }

        const request = new QueryHistoricTimeseriesEnergyRequest(
            period.from,
            period.to,
            channels.map(({ address }) => address),
        );
        const [err, response] = await JsonRpcUtils.handle(
            edge.sendRequest<QueryHistoricTimeseriesEnergyResponse>(service.websocket, request),
        );

        if (err || response == null) {
            return [];
        }

        const energyData = response.result.data;
        const stats: Stat[] = channels.map(({ name, address, format, unit, digitsInfo, hideWhenZero, accentColor }) => {
            const resolvedAccentColor = accentColor ?? defaultAccentColor;
            const rawValue = energyData?.[address.toString()] ?? null;
            if (hideWhenZero && (rawValue === 0 || rawValue == null)) {
                return {
                    name,
                    value: null,
                    ...(unit !== undefined ? { unit } : {}),
                    ...(digitsInfo !== undefined ? { digitsInfo } : {}),
                    ...(resolvedAccentColor !== undefined ? { accentColor: resolvedAccentColor } : {}),
                };
            }
            let value: Stat["value"] = null;
            if (format) {
                value = format(rawValue);
            } else if (unit === Unit.KILO_WATT_HOURS) {
                value = (rawValue ?? 0) / 1000;
            } else {
                value = secondsToDurationParts(rawValue ?? 0);
            }
            return {
                name,
                value,
                ...(unit !== undefined ? { unit } : {}),
                ...(digitsInfo !== undefined ? { digitsInfo } : {}),
                ...(resolvedAccentColor !== undefined ? { accentColor: resolvedAccentColor } : {}),
            };
        });

        if (stats.every((stat) => stat.value == null)) {
            return [];
        }

        return stats;
    }

    public static isTodayPeriod(period: DefaultTypes.HistoryPeriod, now: Date = new Date()): boolean {
        return isSameDay(period.from, now) && isSameDay(period.to, now);
    }

    public static async loadTodayTomorrowOrTotalStats(options: TodayTomorrowOrTotalStatsOptions): Promise<Stat[]> {
        const {
            injector,
            service,
            translate,
            websocket,
            edge,
            config,
            energySource,
            totalEnergyChannel,
            accentColor,
            badgeTextColor,
        } = options;
        const period = service.historyPeriod.value;

        if (!HistoryStatsComponent.isTodayPeriod(period)) {
            if (totalEnergyChannel == null) {
                return [];
            }
            return HistoryStatsComponent.loadStats(
                service,
                [
                    {
                        name: translate.instant("GENERAL.TOTAL"),
                        address: totalEnergyChannel,
                        unit: Unit.KILO_WATT_HOURS,
                    },
                ],
                period,
                accentColor,
            );
        }

        const energyScheduler = new EnergyScheduler(config, edge);
        try {
            await energyScheduler.updateSchedule(edge, websocket, injector);
        } catch {
            return [];
        }

        if (energyScheduler.schedule === GetSchedule.Response.empty) {
            return [];
        }

        const energyToday = energyScheduler.schedule.calculateEnergyFromPower("today", energySource);
        const energyTomorrow = energyScheduler.schedule.calculateEnergyFromPower("tomorrow", energySource);

        return [
            {
                name: translate.instant("GENERAL.TODAY"),
                ...(accentColor !== undefined ? { accentColor } : {}),
                value: energyToday.history,
                unit: Unit.KILO_WATT_HOURS,
                badgeLabel: Formatter.formatSignedValue(energyToday.prediction, {
                    unit: Unit.KILO_WATT_HOURS,
                    locale: translate.getCurrentLang() ?? "en",
                    label: translate.instant("GENERAL.STILL_EXPECTED"),
                }),
                badgeValue: energyToday.prediction,
                valueLabel: translate.instant("GENERAL.SO_FAR"),
                ...(badgeTextColor !== undefined ? { badgeTextColor } : {}),
            },
            {
                name: translate.instant("GENERAL.TOMORROW"),
                ...(accentColor !== undefined ? { accentColor } : {}),
                value: energyTomorrow.prediction,
                unit: Unit.KILO_WATT_HOURS,
                valueLabel: translate.instant("GENERAL.FORECAST"),
            },
        ];
    }
}
