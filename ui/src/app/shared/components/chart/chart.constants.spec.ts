import { ChartDataset } from "chart.js";
import Chart from "chart.js/auto";
import { History } from "src/app/edge/history/common/energy/chart/channels.spec";

import { ChartAxis, HistoryUtils, YAxisType } from "../../utils/utils";
import { ChartConstants } from "./chart.constants";

describe("Chart constants", () => {
    it("syncs live charts without updating a chart destroyed or detached before the layout timer fires", () => {
        jasmine.clock().install();
        const container = document.body.appendChild(document.createElement("div"));
        const charts: Chart<"line">[] = [];
        const plugin = ChartConstants.Plugins.SYNC_CHARTS();
        const createChart = () => {
            const canvas = container.appendChild(document.createElement("canvas"));
            const options = {
                animation: false as const,
                plugins: { legend: { display: false }, syncChart: { group: 1 } },
            };
            const chart = new Chart<"line">(canvas, {
                type: "line",
                data: { datasets: [] },
                options,
                plugins: [plugin],
            });
            charts.push(chart);
            return chart;
        };

        try {
            const removed = createChart();
            const detached = createChart();
            const sibling = createChart();
            removed.destroy();
            detached.canvas.remove();
            const removedUpdate = spyOn(removed, "update").and.callThrough();
            const detachedUpdate = spyOn(detached, "update").and.callThrough();
            const siblingUpdate = spyOn(sibling, "update").and.callThrough();
            const replacementUpdate = spyOn(createChart(), "update").and.callThrough();

            jasmine.clock().tick(100);

            expect(removedUpdate).not.toHaveBeenCalled();
            expect(detachedUpdate).not.toHaveBeenCalled();
            expect(siblingUpdate).toHaveBeenCalledWith("none");
            expect(replacementUpdate).toHaveBeenCalledWith("none");
        } finally {
            charts.filter((chart) => chart.canvas != null).forEach((chart) => chart.destroy());
            container.remove();
            jasmine.clock().uninstall();
        }
    });

    it("#calculateStepSize", () => {
        expect(ChartConstants.calculateStepSize(0, 10)).toEqual(2);
        // Deliberately bypass the input types to exercise the missing-value guards.
        expect(ChartConstants.calculateStepSize(0, null!)).toEqual(null);
        expect(ChartConstants.calculateStepSize(-10, 0)).toEqual(2);
        expect(ChartConstants.calculateStepSize(undefined!, 0)).toEqual(null);

        // min higher than max
        expect(ChartConstants.calculateStepSize(10, 0)).toEqual(null);
    });

    it("#getScaleOptions", () => {
        const yAxis: HistoryUtils.yAxes = { unit: YAxisType.ENERGY, position: "left", yAxisId: ChartAxis.LEFT };
        const datasets: ChartDataset[] = [
            {
                data: History.DAY.dataChannelWithValues!.result.data["_sum/ConsumptionActivePower"],
                label: "consumption",
                yAxisID: ChartAxis.LEFT,
            },
        ];

        // Empty datasets produce nullable fields despite the narrower production return type.
        type ScaleOptions = { min: number | null; max: number | null; stepSize: number | null } | null;

        expect<ScaleOptions>(ChartConstants.getScaleOptions([], yAxis, "line")).toEqual({
            min: null,
            max: null,
            stepSize: null,
        });
        expect(ChartConstants.getScaleOptions(datasets, yAxis, "line")).toEqual({ min: 0, max: 1892, stepSize: 378.4 });
        // Deliberately bypass the input types to exercise missing-dataset handling.
        expect<ScaleOptions>(ChartConstants.getScaleOptions(null!, yAxis, "line")).toEqual({
            min: null,
            max: null,
            stepSize: null,
        });
        expect<ScaleOptions>(ChartConstants.getScaleOptions(null!, null!, "line")).toEqual({
            min: null,
            max: null,
            stepSize: null,
        });
    });
});
