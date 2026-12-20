import { ChangeDetectionStrategy, Component, inject, Injector } from "@angular/core";
import { ReactiveFormsModule } from "@angular/forms";
import { ActivatedRoute } from "@angular/router";
import { FormlyModule } from "@ngx-formly/core";
import { TranslateService } from "@ngx-translate/core";
import { skip, takeUntil } from "rxjs";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { ComponentsBaseModule } from "src/app/shared/components/components.module";
import { PickDateStandaloneComponent } from "src/app/shared/components/pickdate/pickdate-standalone";
import { AbstractFormlyComponent, OeFormlyField, OeFormlyView, } from "src/app/shared/components/shared/oe-formly-component";
import { HistoryStatChannel, HistoryStatsComponent } from "src/app/shared/components/stats/history-stats";
import { Unit } from "src/app/shared/components/stats/stats";
import { ChannelAddress, EdgeConfig, Service } from "src/app/shared/shared";
import { AssertionUtils } from "src/app/shared/utils/assertions/assertions.utils";
import { ChartComponent as PowerChartComponent } from "./chart/power.chart";
import { ChartComponent as StatusChartComponent } from "./chart/status.chart";

@Component({
    selector: "oe-controller-evse-history",
    templateUrl: "../../../../../../shared/components/formly/formly-field-modal/template.html",
    standalone: true,
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [CommonUiModule, ReactiveFormsModule, FormlyModule, ComponentsBaseModule],
})
export class ModalComponent extends AbstractFormlyComponent {
    protected override formlyWrapper: "formly-field-modal" | "formly-field-navigation" = "formly-field-navigation";
    private readonly componentId = inject(ActivatedRoute).snapshot.paramMap.get("componentId");

    constructor() {
        super();
        this.service.historyPeriod.pipe(skip(1), takeUntil(this.stopOnDestroy)).subscribe(() => {
            if (this.componentId != null && this.routeService.getRouteParam("componentId") === this.componentId) {
                this.refreshView();
            }
        });
    }

    public static async generateView(
        injector: Injector,
        config: EdgeConfig,
        component: EdgeConfig.Component,
    ): Promise<OeFormlyView> {
        const translate = injector.get(TranslateService);
        const service = injector.get(Service);

        const meterId = config.getComponentFromOtherComponentsProperty(component.id, "chargePoint.id")?.id ?? null;
        const showStatusChart = config.getComponentsByFactory("Controller.Ess.Time-Of-Use-Tariff").length > 0;

        const statsChannels: HistoryStatChannel[] = meterId
            ? [
                  {
                      name: translate.instant("GENERAL.TOTAL"),
                      address: new ChannelAddress(meterId, "ActiveProductionEnergy"),
                      unit: Unit.KILO_WATT_HOURS,
                  },
              ]
            : [];
        const stats = await HistoryStatsComponent.loadStats(service, statsChannels, service.historyPeriod.value);

        const lines: OeFormlyField[] = [
            {
                type: "component-line",
                component: PickDateStandaloneComponent,
                inputs: {
                    historyPeriods: ["day", "week"],
                },
            },
            {
                type: "component-line",
                component: PowerChartComponent,
                componentWrapperCssClass: "ion-padding",
                inputs: {
                    component,
                    customChartHeightPercentage: 70,
                },
            },
        ];

        if (stats.length > 0) {
            lines.push({
                type: "stats-line",
                stats,
            });
        }

        if (showStatusChart) {
            lines.push({
                type: "component-line",
                component: StatusChartComponent,
                componentWrapperCssClass: "ion-padding ion-padding-bottom",
                inputs: {
                    component,
                },
            });
        }

        return {
            title: component.alias,
            lines,
            component,
        };
    }

    protected override generateView(
        viewContext: Readonly<{ config: EdgeConfig; translate: TranslateService }>,
    ): Promise<OeFormlyView> {
        const component = viewContext.config.getComponentSafely(this.componentId) ?? this.getComponent();
        AssertionUtils.assertIsDefined(component);
        return ModalComponent.generateView(this.injector, viewContext.config, component);
    }
}
