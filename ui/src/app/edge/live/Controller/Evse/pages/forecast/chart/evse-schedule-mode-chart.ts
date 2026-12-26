import { ChangeDetectionStrategy, Component, input } from "@angular/core";
import { TranslateService } from "@ngx-translate/core";
import { BaseChartDirective } from "ng2-charts";
import { NgxSpinnerModule } from "ngx-spinner";
import { ModeDataset, ScheduleModeChartComponent, } from "src/app/shared/components/chart/schedule-mode-chart/schedule-mode-chart";
import { GetSchedule } from "src/app/shared/components/edge/config-components/energy/getSchedule";
import { HistoryDataErrorModule } from "src/app/shared/components/history-data-error/history-data-error.module";
import { ChartConstants } from "src/app/shared/shared";

type EvseModeDefinition = Omit<ModeDataset, "data"> & {
    mode: number;
};

@Component({
    selector: "oe-evse-schedule-mode-chart",
    templateUrl: "../../../../../../history/abstracthistorychart.html",
    standalone: true,
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [BaseChartDirective, HistoryDataErrorModule, NgxSpinnerModule],
})
export class EvseScheduleModeChartComponent extends ScheduleModeChartComponent {
    public readonly componentId = input.required<string>();

    public static getDatasets(
        schedule: GetSchedule.Response,
        componentId: string,
        translate: TranslateService,
    ): ModeDataset[] {
        const definitions: EvseModeDefinition[] = [
            {
                mode: 0,
                color: ChartConstants.Colors.GREY,
                label: translate.instant("EDGE.INDEX.WIDGETS.EVCS.ZERO"),
            },
            {
                mode: 1,
                color: "rgb(25, 19, 82)",
                label: translate.instant("EDGE.INDEX.WIDGETS.EVCS.MINIMUM"),
            },
            {
                mode: 2,
                color: "rgb(51, 102, 0)",
                label: translate.instant("EDGE.INDEX.WIDGETS.EVCS.SURPLUS"),
            },
            {
                mode: 3,
                color: "rgb(0, 204, 204)",
                label: translate.instant("EDGE.INDEX.WIDGETS.EVCS.FORCE_CHARGE"),
            },
        ];

        const values = schedule.data24h.map((entry) => entry.eshs.find((esh) => esh.id === componentId)?.mode ?? null);

        return definitions
            .map<ModeDataset>((definition) => ({
                color: definition.color,
                label: definition.label,
                data: values.map((value) => (value === definition.mode ? 1 : null)),
            }))
            .filter((dataset) => dataset.data.includes(1));
    }

    protected override buildModeDatasets(): ModeDataset[] {
        return EvseScheduleModeChartComponent.getDatasets(this.data, this.componentId(), this.translate);
    }
}
