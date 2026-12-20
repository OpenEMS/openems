import { ChangeDetectionStrategy, Component, inject, Injector } from "@angular/core";
import { ReactiveFormsModule } from "@angular/forms";
import { ActivatedRoute } from "@angular/router";
import { FormlyModule } from "@ngx-formly/core";
import { TranslateService } from "@ngx-translate/core";
import { skip, takeUntil } from "rxjs";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { ChartComponentsModule } from "src/app/shared/components/chart/chart.module";
import { ChartLegendComponent } from "src/app/shared/components/chart/legend/legend";
import { ComponentsBaseModule } from "src/app/shared/components/components.module";
import { HistoryDataErrorModule } from "src/app/shared/components/history-data-error/history-data-error.module";
import { PickDateStandaloneComponent } from "src/app/shared/components/pickdate/pickdate-standalone";
import { PickdateComponentModule } from "src/app/shared/components/pickdate/pickdate.module";
import { AbstractFormlyComponent, OeFormlyField, OeFormlyView, } from "src/app/shared/components/shared/oe-formly-component";
import { HistoryStatChannel, HistoryStatsComponent } from "src/app/shared/components/stats/history-stats";
import { LocaleProvider } from "src/app/shared/provider/locale-provider";
import { ChannelAddress, EdgeConfig, Service } from "src/app/shared/shared";
import { Language } from "src/app/shared/type/language";
import { AssertionUtils } from "src/app/shared/utils/assertions/assertions.utils";
import { SharedControllerIoHeatpump } from "../../shared/shared";
import { ChartComponent } from "../chart/chart";
import cz from "../shared/i18n/cz.json";
import de from "../shared/i18n/de.json";
import en from "../shared/i18n/en.json";
import es from "../shared/i18n/es.json";
import fr from "../shared/i18n/fr.json";
import ja from "../shared/i18n/ja.json";
import lt from "../shared/i18n/lt.json";
import nl from "../shared/i18n/nl.json";
import sv from "../shared/i18n/sv.json";

@Component({
    selector: "controller-io-heatpump-overview",
    templateUrl: "../../../../../../../shared/components/formly/formly-field-modal/template.html",
    standalone: true,
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [
        CommonUiModule,
        LocaleProvider,
        ReactiveFormsModule,
        FormlyModule,
        ChartComponentsModule,
        PickdateComponentModule,
        HistoryDataErrorModule,
        ComponentsBaseModule,
    ],
})
export class ControllerIoHeatpumpHistoryComponent extends AbstractFormlyComponent {
    protected override formlyWrapper:
        "formly-field-modal" | "formly-field-navigation" | "formly-field-waiting-spinner" = "formly-field-navigation";
    private readonly componentId = inject(ActivatedRoute).snapshot.paramMap.get("componentId");
    private readonly translationsReady: Promise<void>;

    constructor() {
        super();
        this.translationsReady = Language.normalizeAdditionalTranslationFiles({
            cs: cz,
            de,
            en,
            es,
            fr,
            ja,
            lt,
            nl,
            sv,
        }).then((translations) => {
            for (const { lang, translation, shouldMerge } of translations) {
                this.translate.setTranslation(lang, translation, shouldMerge);
            }
        });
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
                component: ChartComponent,
                inputs: {
                    isOnlyChart: true,
                    component: component,
                    customChartHeightPercentage: 60,
                },
            },
            {
                type: "component-line",
                component: ChartLegendComponent,
                inputs: {
                    description: SharedControllerIoHeatpump.getHeatPumpStates(translate),
                    title: translate.instant("LEGEND_DESCRIPTION"),
                },
            },
        ];

        const statsChannels = ControllerIoHeatpumpHistoryComponent.buildStatsChannels(translate, component);
        const stats = await HistoryStatsComponent.loadStats(service, statsChannels, service.historyPeriod.value);
        if (stats.length > 0) {
            lines.push({
                type: "stats-line",
                stats,
            });
        }

        return {
            title: component.alias,
            helpKey: "REDIRECT.CONTROLLER_IO_HEAT_PUMP_SG_READY",
            lines,
            component,
        };
    }

    private static buildStatsChannels(
        translate: TranslateService,
        component: EdgeConfig.Component,
    ): HistoryStatChannel[] {
        return [
            {
                name: translate.instant("EDGE.INDEX.WIDGETS.HEAT_PUMP.NORMAL_OPERATION"),
                address: new ChannelAddress(component.id, "RegularStateTime"),
                hideWhenZero: true,
            },
            {
                name: translate.instant("EDGE.INDEX.WIDGETS.HEAT_PUMP.SWITCH_ON_REC"),
                address: new ChannelAddress(component.id, "RecommendationStateTime"),
                hideWhenZero: true,
            },
            {
                name: translate.instant("EDGE.INDEX.WIDGETS.HEAT_PUMP.SWITCH_ON_COM"),
                address: new ChannelAddress(component.id, "ForceOnStateTime"),
                hideWhenZero: true,
            },
            {
                name: translate.instant("EDGE.INDEX.WIDGETS.HEAT_PUMP.LOCK"),
                address: new ChannelAddress(component.id, "LockStateTime"),
                hideWhenZero: true,
            },
        ];
    }

    protected override async generateView(): Promise<OeFormlyView> {
        await this.translationsReady;
        const component = this.getConfig().getComponentSafely(this.componentId) ?? this.getComponent();
        AssertionUtils.assertIsDefined(component);
        return ControllerIoHeatpumpHistoryComponent.generateView(this.injector, component);
    }
}
