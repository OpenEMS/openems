import { ChangeDetectionStrategy, Component, computed, input } from "@angular/core";
import { CommonUiModule } from "../../common-ui.module";
import { ComponentsBaseModule } from "../components.module";
import { OeFormlyField } from "../shared/oe-formly-component";

export enum Unit {
    KILO_WATT_HOURS = "kWh",
    WATT_HOURS = "Wh",
    KILO_WATT = "kW",
    WATT = "W",
    PERCENT = "%",
    HOURS = "h",
    MINUTES = "m",
    SECONDS = "s",
}

type ChannelStat = Omit<OeFormlyField.ValueFromChannelsLine, "type">;

type StatPresentation = {
    accentColor?: string;
    badgeLabel?: string;
    badgeTextColor?: string;
    badgeValue?: number | null;
    digitsInfo?: string;
    valueLabel?: string;
};

type ValueStat = {
    name: string;
    value: number | string | StatPart[] | null;
    unit?: Unit;
};

type NormalizedStat = StatPresentation &
    (
        | { kind: "channel"; stat: ChannelStat }
        | { kind: "number"; name: string; value: number; unit?: Unit }
        | { kind: "parts"; name: string; parts: StatPart[]; unit?: Unit }
        | { kind: "text"; name: string; value: string; unit?: Unit }
    );

@Component({
    selector: "oe-stats-line",
    templateUrl: "./stats.html",
    styleUrl: "./stats.scss",
    standalone: true,
    changeDetection: ChangeDetectionStrategy.OnPush,
    imports: [CommonUiModule, ComponentsBaseModule],
})
export class StatsComponent {
    public readonly stats = input.required<Stat[]>();

    private readonly normalizedStats = computed<NormalizedStat[]>(() => {
        const result: NormalizedStat[] = [];

        for (const stat of this.stats()) {
            if (stat.value == null) {
                continue;
            }
            const isBadgeZero = stat.badgeValue != null && Math.round(stat.badgeValue) === 0;
            const presentation: StatPresentation = {
                accentColor: stat.accentColor,
                ...(isBadgeZero ? {} : { badgeLabel: stat.badgeLabel }),
                badgeTextColor: stat.badgeTextColor,
                badgeValue: stat.badgeValue,
                digitsInfo: stat.digitsInfo,
                valueLabel: stat.valueLabel,
            };
            if ("channelsToSubscribe" in stat) {
                result.push({ ...presentation, kind: "channel", stat });
                continue;
            }
            const base = { name: stat.name, unit: stat.unit };
            if (typeof stat.value === "number") {
                result.push({ ...presentation, ...base, kind: "number", value: stat.value });
            } else if (Array.isArray(stat.value)) {
                result.push({ ...presentation, ...base, kind: "parts", parts: stat.value });
            } else {
                result.push({ ...presentation, ...base, kind: "text", value: stat.value });
            }
        }

        return result;
    });
}

export type StatPart = {
    value: number;
    unit?: Unit;
};

export function secondsToDurationParts(seconds: number): StatPart[] {
    const totalMinutes = Math.round(seconds / 60);
    const hours = Math.floor(totalMinutes / 60);
    const minutes = totalMinutes % 60;

    if (hours <= 23 && minutes > 0) {
        return [
            { value: hours, unit: Unit.HOURS },
            { value: minutes, unit: Unit.MINUTES },
        ];
    }

    return [{ value: hours, unit: Unit.HOURS }];
}

export type Stat = StatPresentation & (ChannelStat | ValueStat);
