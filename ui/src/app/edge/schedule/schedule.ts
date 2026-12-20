import { Component, computed, effect, Type, untracked } from "@angular/core";
import { FormGroup, ReactiveFormsModule } from "@angular/forms";
import { FormlyModule } from "@ngx-formly/core";
import { TranslateModule } from "@ngx-translate/core";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { ScheduleChartComponent } from "src/app/shared/components/chart/schedule-chart/schedule-chart";
import { TimeLineChartComponent } from "src/app/shared/components/chart/timeline-chart/timeline-chart";
import { EnergyScheduler } from "src/app/shared/components/edge/config-components/energy/energy";
import { GetSchedule } from "src/app/shared/components/edge/config-components/energy/getSchedule";
import { AbstractFormlyComponent, OeFormlyField, OeFormlyView, ViewContext, } from "src/app/shared/components/shared/oe-formly-component";
import { ScheduleNotification } from "src/app/shared/jsonrpc/notification/schedule-notification";
import { EdgeConfig } from "src/app/shared/shared";
import { Role } from "src/app/shared/type/role";
import { SubscriptionSignal } from "src/app/shared/type/signal/subscription-signal";
import { TSignalValue } from "src/app/shared/type/utility";
import { environment } from "src/environments";
import { ConsumptionChartComponent } from "../live/common/consumption/new-navigation/chart/consumption-chart-component";
import { GridBuyChartComponent } from "../live/common/grid/new-navigation/chart/grid-buy-chart";
import { GridSellChartComponent } from "../live/common/grid/new-navigation/chart/grid-sell-chart";
import { GridBuyPriceChartComponent } from "../live/common/grid/new-navigation/chart/price-buy-price-chart";
import { GridSellPriceChartComponent } from "../live/common/grid/new-navigation/chart/price-sell-price-chart";
import { ProductionChartComponent } from "../live/common/production/new-navigation/chart/production-chart-component";
import { ChargeDischargeChartComponent } from "../live/common/storage/new-navigation/chart/charge-discharge-chart";
import { ModeChartComponent } from "../live/common/storage/new-navigation/chart/mode-chart";
import { SocChartComponent } from "../live/common/storage/new-navigation/chart/soc-chart";
import { SharedEssModes } from "../live/common/storage/shared/ess-mode";
import { EvseScheduleModeChartComponent } from "../live/Controller/Evse/pages/forecast/chart/evse-schedule-mode-chart";
import { ScheduleChartFilterComponent, ScheduleChartFilterOption } from "./schedule-chart-filter";
import { ScheduleChartOrder, ScheduleViewModel } from "./schedule-chart-order";

@Component({
    selector: "oe-schedule",
    templateUrl: "../../shared/components/formly/formly-field-modal/template.html",
    imports: [CommonUiModule, ReactiveFormsModule, FormlyModule, TranslateModule],
})
export class ScheduleComponent extends AbstractFormlyComponent<ScheduleViewModel> {
    protected override formlyWrapper:
        "formly-field-modal" | "formly-field-navigation" | "formly-field-waiting-spinner" = "formly-field-navigation";

    private readonly chartOrder = new ScheduleChartOrder(() => this.form());
    private lastRenderedSchedule: unknown = null;
    private lastRenderedOrder: string[] = [];

    private readonly scheduleSignal = computed<TSignalValue<SubscriptionSignal<ScheduleNotification["params"]>> | null>(
        () => {
            const edge = this.service.currentEdge();
            if (edge == null) {
                return null;
            }

            return edge.getSchedule()();
        },
    );

    constructor() {
        super();
        effect(() => {
            const scheduleState = this.scheduleSignal();
            const order = this.chartOrder.order();
            if (this.lastRenderedSchedule === null) {
                return;
            }

            if (
                (scheduleState != null && scheduleState !== this.lastRenderedSchedule) ||
                order !== this.lastRenderedOrder
            ) {
                this.refreshView();
            }
        });
    }

    protected override getFormGroup(): FormGroup {
        return this.chartOrder.createFormGroup();
    }

    protected override async generateView(viewContext: ViewContext): Promise<OeFormlyView<ScheduleViewModel>> {
        const energyScheduler = new EnergyScheduler(viewContext.config, viewContext.edge);
        await energyScheduler.updateSchedule(viewContext.edge, this.service.websocket, this.injector);
        const schedule = energyScheduler.schedule;
        this.lastRenderedSchedule = untracked(viewContext.edge.getSchedule());
        this.lastRenderedOrder = untracked(this.chartOrder.order);

        type ChartSection = {
            id: string;
            name: string;
            lines: OeFormlyField<ScheduleViewModel>[];
        };

        const buildSection = <T extends ScheduleChartComponent>(
            id: string,
            component: Type<T>,
            name: string,
            channelName: keyof GetSchedule.Response["result"]["data"][number]["_sum"] | null = null,
            inputs: Record<string, unknown> = {},
        ): ChartSection[] => {
            if (channelName != null && !schedule.hasDataForChannel(channelName)) {
                return [];
            }

            const hide = (model: ScheduleViewModel) => this.chartOrder.isHidden(id, model);
            return [
                {
                    id,
                    name,
                    lines: [
                        {
                            type: "name-line",
                            name,
                            hide,
                        },
                        {
                            type: "component-line",
                            component,
                            inputs: {
                                edge: viewContext.edge,
                                data: schedule,
                                ...inputs,
                            },
                            hide,
                        },
                    ],
                },
            ];
        };

        const translate = viewContext.translate;
        const modeSource = SharedEssModes.getSource(viewContext.config);
        const sections: ChartSection[] = [
            ...buildSection(
                "production",
                ProductionChartComponent,
                translate.instant("GENERAL.PRODUCTION"),
                "ProductionActivePower",
            ),
            ...buildSection(
                "consumption",
                ConsumptionChartComponent,
                translate.instant("GENERAL.CONSUMPTION"),
                "ConsumptionActivePower",
            ),
            ...buildSection(
                "gridBuyPrice",
                GridBuyPriceChartComponent,
                translate.instant("GENERAL.GRID_BUY_PRICE"),
                "GridBuyPrice",
            ),
            ...buildSection(
                "gridSellPrice",
                GridSellPriceChartComponent,
                translate.instant("GENERAL.GRID_SELL_PRICE"),
                "GridSellPrice",
            ),
            ...buildSection("gridBuy", GridBuyChartComponent, translate.instant("GENERAL.GRID_BUY"), "GridActivePower"),
            ...buildSection(
                "gridSell",
                GridSellChartComponent,
                translate.instant("GENERAL.GRID_SELL"),
                "GridActivePower",
            ),
            ...buildSection(
                "chargeDischarge",
                ChargeDischargeChartComponent,
                translate.instant("GENERAL.CHARGE_DISCHARGE"),
                "EssDischargePower",
            ),
            ...buildSection("soc", SocChartComponent, translate.instant("GENERAL.SOC"), "EssSoc"),
            ...(modeSource != null && schedule !== GetSchedule.Response.empty
                ? buildSection("mode", ModeChartComponent, translate.instant("GENERAL.MODE"), null, { modeSource })
                : []),
            ...viewContext.config
                .getComponentsByFactory("Evse.Controller.Single")
                .filter((evse) => evse.isEnabled && schedule.hasModeForEsh(evse.id))
                .flatMap((evse) =>
                    buildSection(evse.id, EvseScheduleModeChartComponent, evse.alias || evse.id, null, {
                        componentId: evse.id,
                    }),
                ),
        ];

        const orderedSections = this.chartOrder.applyOrder(sections);
        const chartOptions: ScheduleChartFilterOption[] = orderedSections.map(({ id, name }) => ({ id, name }));
        const chartLines = orderedSections.flatMap((section, index) =>
            index === 0
                ? section.lines.map((line) => ({ ...line, cssClass: "ion-padding-top-triple" }))
                : section.lines,
        );

        const filterLine: OeFormlyField<ScheduleViewModel>[] = [
            chartOptions.length > 1,
            viewContext.user?.isAtLeast(Role.ADMIN) ?? false,
            environment.debugMode,
        ].every(Boolean)
            ? [
                  {
                      type: "component-line",
                      component: ScheduleChartFilterComponent,
                      inputs: this.chartOrder.createFilterInputs(chartOptions),
                  },
              ]
            : [];

        return {
            lines: [
                {
                    type: "component-line",
                    component: TimeLineChartComponent,
                    inputs: {
                        data: schedule,
                    },
                    componentWrapperCssClass: "ion-position-sticky ion-background-color",
                },
                ...filterLine,
                ...chartLines,
            ],
            title: translate.instant("MENU.SCHEDULE"),
            useCiFont: true,
            component: new EdgeConfig.Component(),
        };
    }
}
