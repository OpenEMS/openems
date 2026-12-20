import { DestroyRef, effect, EffectRef, Injector, untracked } from "@angular/core";
import { isTomorrow, subHours } from "date-fns";
import { EdgePermission, Websocket } from "src/app/shared/shared";
import { NumberUtils } from "src/app/shared/utils/number/number-utils";

import { Edge } from "../../edge";
import { EdgeConfig } from "../../edgeconfig";
import { GetSchedule } from "./getSchedule";

export class EnergyScheduler extends EdgeConfig.Component {
    public static readonly nowToHistoryInHours: number = 4;

    private _schedule: GetSchedule.Response = GetSchedule.Response.empty;
    private cachedScheduleValue: unknown = null;
    private cachedScheduleResponse: GetSchedule.Response = GetSchedule.Response.empty;

    constructor(
        private readonly config: EdgeConfig | null,
        private readonly edge: Edge | null = null,
    ) {
        const component = config?.getFirstComponentByFactoryId("Core.Energy") ?? new EdgeConfig.Component();
        super(
            component.id,
            component.alias,
            component.isEnabled,
            false,
            component.factoryId,
            component.properties,
            component.channels,
        );
    }

    public get schedule(): GetSchedule.Response {
        if (this.edge != null && EdgePermission.hasScheduleNotification(this.edge)) {
            const state = this.edge.getSchedule()();
            if (state.status === "subscribed" && state.value !== null) {
                if (state.value.data.length === 0) {
                    return GetSchedule.Response.empty;
                }
                if (state.value !== this.cachedScheduleValue) {
                    this.cachedScheduleValue = state.value;
                    this.cachedScheduleResponse = new GetSchedule.Response("", { data: state.value.data });
                }
                return this.cachedScheduleResponse;
            }
        }

        return this._schedule;
    }

    public static hasRequiredEdgeVersion(edge: Edge) {
        return edge.isVersionAtLeast("2026.6.2");
    }

    /**
     * Gets the index of the first schedule entry that is tomorrow.
     *
     * @param schedule The summarized schedule data
     * @returns The index of the first entry tomorrow, or null if the schedule contains no data for tomorrow, e.g. when
     *   it was fetched in the early morning before the schedule window crosses midnight
     */
    private static getTomorrowIndex(
        schedule: ReturnType<GetSchedule.Response["summarizeData24hForChannel"]>,
    ): number | null {
        const tomorrowIndex = schedule.labels.findIndex((el) => isTomorrow(el));

        return tomorrowIndex === -1 ? null : tomorrowIndex;
    }

    public async updateSchedule(
        edge: Edge,
        websocket: Websocket,
        injector: Injector,
        fromDate: Date = subHours(new Date(), EnergyScheduler.nowToHistoryInHours),
    ): Promise<void> {
        if (this.isEnergySchedulerV1() || !EnergyScheduler.hasRequiredEdgeVersion(edge)) {
            return;
        }

        if (EdgePermission.hasScheduleNotification(edge)) {
            await this.waitForSchedule(edge, injector);
            const state = untracked(edge.getSchedule());
            if (state.status === "subscribed" && state.value !== null) {
                return;
            }
        }

        this._schedule = (await edge.loadFallbackSchedule(websocket, fromDate)) ?? GetSchedule.Response.empty;
    }

    public getFutureEnergyTillEndOfDayByChannel(
        channel: keyof GetSchedule.Response["result"]["data"][number]["_sum"],
    ): number | null {
        const schedule = this.schedule.summarizeData24hForChannel(channel);
        const tomorrowIndex = EnergyScheduler.getTomorrowIndex(schedule);

        if (tomorrowIndex === null) {
            return null;
        }
        const futurePowerToday = schedule.prediction.slice(0, tomorrowIndex - 1);
        const futureEnergyToday = NumberUtils.ceilSafely(
            NumberUtils.divideSafely(
                futurePowerToday.reduce((acc, curr) => NumberUtils.addSafely(acc, curr), 0),
                4,
            ),
        );
        return futureEnergyToday;
    }

    public getFutureEnergyTillEndOfDayByChannelWithConverter(
        channel: keyof GetSchedule.Response["result"]["data"][number]["_sum"],
        converter: (value: number | null) => number | null,
    ): number | null {
        const schedule = this.schedule.summarizeData24hForChannel(channel);
        const tomorrowIndex = EnergyScheduler.getTomorrowIndex(schedule);

        if (tomorrowIndex === null) {
            return null;
        }
        const futurePowerToday = schedule.prediction.slice(0, tomorrowIndex - 1);
        const cleanedFuturePowerToday = futurePowerToday.map((power) => converter(power));
        const futureEnergyToday = NumberUtils.ceilSafely(
            NumberUtils.divideSafely(
                cleanedFuturePowerToday.reduce((acc, curr) => NumberUtils.addSafely(acc, curr), 0),
                4,
            ),
        );
        return futureEnergyToday;
    }

    public isEnergySchedulerV1(): boolean {
        if (this.config === null) {
            return false;
        }
        return this.config.getComponentSafely("_energy")?.getPropertyFromComponent("version") === "V1_ESS_ONLY";
    }

    private waitForSchedule(edge: Edge, injector: Injector): Promise<void> {
        const destroyRef = injector.get(DestroyRef);
        const schedule = edge.getSchedule();
        const isReady = (state: ReturnType<typeof schedule>): boolean =>
            state.status === "unsubscribed" ||
            (state.status === "subscribed" && state.value !== null) ||
            state.status === "failed";

        if (isReady(untracked(schedule))) {
            return Promise.resolve();
        }

        return new Promise<void>((resolve) => {
            let effectRef: EffectRef | null = null;
            let unregisterDestroy: (() => void) | null = null;
            let timeoutId: ReturnType<typeof setTimeout> | null = null;

            const finish = () => {
                if (timeoutId !== null) {
                    clearTimeout(timeoutId);
                    timeoutId = null;
                }
                effectRef?.destroy();
                effectRef = null;
                unregisterDestroy?.();
                unregisterDestroy = null;
                resolve();
            };

            timeoutId = setTimeout(finish, 5000);
            unregisterDestroy = destroyRef.onDestroy(finish);
            effectRef = untracked(() =>
                effect(
                    () => {
                        if (isReady(schedule())) {
                            finish();
                        }
                    },
                    { injector: injector },
                ),
            );
        });
    }
}
