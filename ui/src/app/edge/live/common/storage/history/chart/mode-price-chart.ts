import { ChangeDetectionStrategy, Component } from "@angular/core";
import { TranslateService } from "@ngx-translate/core";
import { BaseChartDirective } from "ng2-charts";
import { NgxSpinnerModule } from "ngx-spinner";
import { ChronoUnit, Resolution } from "src/app/edge/history/shared";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { AbstractHistoryChart } from "src/app/shared/components/chart/abstracthistorychart";
import { ChartComponentsModule } from "src/app/shared/components/chart/chart.module";
import { MetaComponent } from "src/app/shared/components/edge/config-components/meta/meta";
import { HistoryDataErrorModule } from "src/app/shared/components/history-data-error/history-data-error.module";
import { ChannelAddress, ChartConstants, Currency, EdgeConfig } from "src/app/shared/shared";
import { ChartAxis, HistoryUtils, TimeOfUseTariffUtils, YAxisType } from "src/app/shared/utils/utils";
import { EssMode, SharedEssModes } from "../../shared/ess-mode";

@Component({
    selector: "oe-common-storage-mode-price-chart",
    templateUrl: "../../../../../../shared/components/chart/abstracthistorychart.html",
    standalone: true,
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [CommonUiModule, BaseChartDirective, ChartComponentsModule, HistoryDataErrorModule, NgxSpinnerModule],
})
export class StorageModePriceChartComponent extends AbstractHistoryChart {
    public static getChartData(translate: TranslateService, config: EdgeConfig): HistoryUtils.ChartData {
        const singleController = SharedEssModes.getActiveSingleController(config);
        const modeDefinitions = SharedEssModes.getModeDefinitions(translate);
        const chartModes: readonly EssMode[] = [
            EssMode.GridBuyLimit,
            EssMode.FuseProtection,
            EssMode.GridSellLimit,
            EssMode.EmergencyCapacityReserve,
            EssMode.Balancing,
            EssMode.DelayDischarge,
            EssMode.ChargeFromGrid25,
            EssMode.DelayCharge,
            EssMode.DischargeConsumption,
            EssMode.DischargeToGrid,
            EssMode.LimitCharge,
            EssMode.ForceCharge,
            EssMode.ForceDischarge,
        ];
        const currency = new MetaComponent(config).getCurrency();
        return {
            input:
                singleController == null
                    ? []
                    : [
                          {
                              name: "Mode",
                              powerChannel: new ChannelAddress(singleController.id, "ActualMode"),
                              converter: (value) => value * 1000,
                          },
                          {
                              name: "Price",
                              powerChannel: new ChannelAddress("_sum", "GridBuyPrice"),
                              converter: (value) => TimeOfUseTariffUtils.formatPrice(value * 1000),
                          },
                          {
                              name: "GridBuy",
                              powerChannel: new ChannelAddress("_sum", "GridActivePower"),
                              converter: HistoryUtils.ValueConverter.NEGATIVE_AS_ZERO,
                          },
                      ],
            output: (data) => {
                const modes = (data["Mode"] ?? []).map((value) => {
                    if (value == null) {
                        return null;
                    }
                    if (SharedEssModes.isChargeFromGridMode(value) === true) {
                        return EssMode.ChargeFromGrid25;
                    }
                    return chartModes.some((mode) => mode === value) === true ? value : null;
                });
                return [
                    ...chartModes
                        .filter((mode) => modes.includes(mode) === true)
                        .map((mode) => ({
                            name: modeDefinitions[mode].label,
                            color: modeDefinitions[mode].color,
                            converter: () =>
                                // Use 1 as a placeholder bar height so modes remain visible when no price data exists.
                                modes.map((value, index) => (value === mode ? (data["Price"]?.[index] ?? 1) : null)),
                            stack: 1,
                            custom: { type: "bar" as const },
                            order: 2,
                        })),
                    {
                        name: translate.instant("GENERAL.GRID_BUY_ADVANCED"),
                        color: ChartConstants.Colors.BLUE_GREY,
                        converter: () => data["GridBuy"],
                        yAxisId: ChartAxis.RIGHT,
                        custom: { type: "line" as const },
                        hiddenOnInit: true,
                        order: 0,
                    },
                ];
            },
            tooltip: { formatNumber: ChartConstants.NumberFormat.ZERO_TO_TWO },
            yAxes: [
                {
                    unit: YAxisType.CURRENCY,
                    position: "left",
                    yAxisId: ChartAxis.LEFT,
                    customTitle: currency == null ? "" : Currency.getChartCurrencyUnitLabel(currency),
                    scale: { dynamicScale: true },
                },
                { unit: YAxisType.POWER, position: "right", yAxisId: ChartAxis.RIGHT, displayGrid: false },
            ],
        };
    }

    protected override getChartData(): HistoryUtils.ChartData {
        return StorageModePriceChartComponent.getChartData(this.translate, this.config);
    }

    protected override queryHistoricTimeseriesData(from: Date, to: Date, _resolution?: Resolution) {
        // Mode IDs must not be averaged into daily or hourly values.
        return super.queryHistoricTimeseriesData(from, to, { unit: ChronoUnit.Type.MINUTES, value: 15 });
    }

    protected override async loadChart(): Promise<void> {
        this.labels = [];
        this.errorResponse = null;
        await this.loadLineChart(ChronoUnit.Type.MINUTES);
        const prices = this.channelData.data["Price"] ?? [];
        const hasPrices = prices.some((value) => value != null);
        if (hasPrices === false && this.chartObject != null) {
            const leftAxisConfig = this.chartObject.yAxes.find((axis) => axis.yAxisId === ChartAxis.LEFT);
            if (leftAxisConfig != null) {
                leftAxisConfig.scale = { dynamicScale: false };
            }
            const leftAxis = this.options?.scales?.[ChartAxis.LEFT];
            if (leftAxis != null) {
                leftAxis.min = 0;
                leftAxis.max = 1;
                leftAxis.display = false;
            }
        }
        const tooltipCallbacks = this.options?.plugins?.tooltip?.callbacks;
        if (tooltipCallbacks?.label != null) {
            const defaultLabel = tooltipCallbacks.label;
            tooltipCallbacks.label = function (item) {
                if (item.dataset.yAxisID === ChartAxis.LEFT && prices[item.dataIndex] == null) {
                    return item.dataset.label ?? "";
                }
                return defaultLabel.call(this, item);
            };
        }
        const xAxis = this.options?.scales?.["x"];
        if (xAxis != null) {
            xAxis.grid = { offset: false };
        }
        this.setChartConfig.emit({
            chartType: this.chartType,
            datasets: this.datasets,
            labels: this.labels,
            options: this.options,
        });
        this.viewHeight = this.calculateViewHeight();
    }
}
