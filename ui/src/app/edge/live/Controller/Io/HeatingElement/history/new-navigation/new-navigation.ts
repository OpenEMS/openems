import { ChangeDetectionStrategy, Component, inject, Injector } from "@angular/core";
import { ReactiveFormsModule } from "@angular/forms";
import { ActivatedRoute } from "@angular/router";
import { IonicModule } from "@ionic/angular";
import { FormlyModule } from "@ngx-formly/core";
import { TranslateModule, TranslateService } from "@ngx-translate/core";
import { skip, takeUntil } from "rxjs";
import { ComponentsBaseModule } from "src/app/shared/components/components.module";
import { PickDateStandaloneComponent } from "src/app/shared/components/pickdate/pickdate-standalone";
import { AbstractFormlyComponent, OeFormlyField, OeFormlyView, } from "src/app/shared/components/shared/oe-formly-component";
import { HistoryStatChannel, HistoryStatsComponent } from "src/app/shared/components/stats/history-stats";
import { Unit } from "src/app/shared/components/stats/stats";
import { ChannelAddress, EdgeConfig, Service } from "src/app/shared/shared";
import { AssertionUtils } from "src/app/shared/utils/assertions/assertions.utils";
import { HeatingElementComponent } from "../../util/utils";
import { ControllerIoHeatingElementChartComponent } from "../chart/chart";

@Component({
    selector: "oe-controller-heating-element-history",
    templateUrl: "../../../../../../../shared/components/formly/formly-field-modal/template.html",
    standalone: true,
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [IonicModule, ReactiveFormsModule, FormlyModule, TranslateModule, ComponentsBaseModule],
})
export class ControllerHeatingElementHistoryComponent extends AbstractFormlyComponent {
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

    public static async generateView(injector: Injector, component: EdgeConfig.Component): Promise<OeFormlyView> {
        const translate = injector.get(TranslateService);
        const service = injector.get(Service);

        const lines: OeFormlyField[] = [
            {
                type: "component-line",
                component: PickDateStandaloneComponent,
            },
            {
                type: "component-line",
                component: ControllerIoHeatingElementChartComponent,
                inputs: {
                    isOnlyChart: true,
                    component,
                    customChartHeightPercentage: 60,
                },
            },
        ];
        const statsChannels = ControllerHeatingElementHistoryComponent.buildStatsChannels(
            translate,
            service,
            component,
        );
        const stats = await HistoryStatsComponent.loadStats(service, statsChannels, service.historyPeriod.value);
        if (stats.length > 0) {
            lines.push({
                type: "stats-line",
                stats,
            });
        }

        return {
            title: component.alias,
            helpKey: "REDIRECT.CONTROLLER_IO_HEATING_ELEMENT",
            lines,
            component,
        };
    }

    private static buildStatsChannels(
        translate: TranslateService,
        service: Service,
        component: EdgeConfig.Component,
    ): HistoryStatChannel[] {
        const edge = service.currentEdge();
        if (edge == null) {
            return [];
        }

        const heatingElement = new HeatingElementComponent(component, edge);
        const levels = heatingElement.getActiveLevels();
        const meter = edge.getCurrentConfig()?.getComponentSafely(component.properties["meter.id"] ?? null);
        const consumptionMeter = meter?.isEnabled ? meter : null;

        const channels: HistoryStatChannel[] = levels.map((level) => ({
            name: translate.instant("EDGE.HISTORY.ACTIVE_DURATION_WITH_LEVEL", { level }),
            address: new ChannelAddress(component.id, heatingElement.getLevelDurationChannelId(level)),
        }));

        if (consumptionMeter) {
            channels.push({
                name: translate.instant("GENERAL.CONSUMPTION"),
                address: new ChannelAddress(consumptionMeter.id, "ActiveProductionEnergy"),
                unit: Unit.KILO_WATT_HOURS,
                digitsInfo: "1.0-1",
            });
        }

        return channels;
    }

    protected override generateView(): Promise<OeFormlyView> {
        const component = this.getConfig().getComponentSafely(this.componentId) ?? this.getComponent();
        AssertionUtils.assertIsDefined(component);
        return ControllerHeatingElementHistoryComponent.generateView(this.injector, component);
    }
}
