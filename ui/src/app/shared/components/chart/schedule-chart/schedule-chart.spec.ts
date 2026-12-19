import { ChartOptions } from "chart.js";
import Chart from "chart.js/auto";
import { ChartAxis } from "src/app/shared/utils/utils";
import { ScheduleChartComponent } from "./schedule-chart";

describe("ScheduleChartComponent.normalizeLines", () => {
    it("fills gaps with zero when switching between charge and discharge lines", () => {
        const result = ScheduleChartComponent.normalizePositiveNegativeLines([
            -10, -11, -12, 20, 21, 22, -30, -31, -32,
        ]);

        expect(result.positive).toEqual([null, null, 0, 20, 21, 22, null, null, null]);
        expect(result.negative).toEqual([10, 11, 12, null, null, 0, 30, 31, 32]);

        // TODO Even better would be this, but it leads to overlapping chart lines
        // expect(result.positive).toEqual([10, 11, 12, 0, null, 0, 30, 31, 32]);
        // expect(result.negative).toEqual([null, null, 0, 20, 21, 22, 0, null, null]);
    });
});

describe("ScheduleChartComponent.loadChart", () => {
    it("initializes Chart.js with an explicit left y-axis even when datasets are empty", async () => {
        const options: ChartOptions = {
            scales: {
                x: {
                    ticks: {},
                },
            },
            plugins: {
                legend: {
                    labels: {},
                },
                tooltip: {
                    callbacks: {},
                },
            },
        };
        const instance = Object.create(ScheduleChartComponent.prototype) as {
            edge: object;
            data: { getLabels24h: () => unknown[] };
            options: ChartOptions;
            stopSpinner: () => void;
            loadChart: () => Promise<void>;
        };
        instance.edge = {};
        instance.data = { getLabels24h: () => [] };
        instance.options = options;
        instance.stopSpinner = () => {};

        await instance.loadChart();

        expect(options.scales?.[ChartAxis.LEFT]).toEqual(
            jasmine.objectContaining({
                position: "left",
            }),
        );

        const canvas = document.body.appendChild(document.createElement("canvas"));
        let chart: Chart | null = null;
        try {
            chart = new Chart(canvas, {
                type: "line",
                data: {
                    labels: [],
                    datasets: [],
                },
                options,
            });
            expect(chart.scales[ChartAxis.LEFT].axis).toBe("y");
        } finally {
            chart?.destroy();
            canvas.remove();
        }
    });
});
