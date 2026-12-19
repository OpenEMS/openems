import { ChangeDetectionStrategy, Component, inject, Injector } from "@angular/core";
import { ReactiveFormsModule } from "@angular/forms";
import { Router } from "@angular/router";
import { FormlyModule } from "@ngx-formly/core";
import { TranslateService } from "@ngx-translate/core";
import { skip, takeUntil } from "rxjs";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { ComponentsBaseModule } from "src/app/shared/components/components.module";
import { PickDateStandaloneComponent } from "src/app/shared/components/pickdate/pickdate-standalone";
import { AbstractFormlyComponent, OeFormlyField, OeFormlyView, } from "src/app/shared/components/shared/oe-formly-component";
import { HistoryStatsComponent } from "src/app/shared/components/stats/history-stats";
import { ChannelAddress, ChartConstants, Edge, EdgeConfig, Service, Websocket } from "src/app/shared/shared";
import { ChartComponent } from "../chart/chart";

@Component({
    selector: "oe-common-consumption-new-navigation",
    templateUrl: "../../../../../../shared/components/formly/formly-field-modal/template.html",
    standalone: true,
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [CommonUiModule, ReactiveFormsModule, FormlyModule, ComponentsBaseModule],
})
export class CommonConsumptionHistoryComponent extends AbstractFormlyComponent {
    protected override formlyWrapper: "formly-field-modal" | "formly-field-navigation" = "formly-field-navigation";
    private readonly router = inject(Router);

    constructor() {
        super();
        this.service.historyPeriod.pipe(skip(1), takeUntil(this.stopOnDestroy)).subscribe(() => {
            if (this.router.url.includes("common/consumption/history")) {
                this.refreshView();
            }
        });
    }

    public static async generateView(injector: Injector, edge: Edge, config: EdgeConfig): Promise<OeFormlyView> {
        const translate = injector.get(TranslateService);
        const service = injector.get(Service);
        const websocket = injector.get(Websocket);

        const stats = await HistoryStatsComponent.loadTodayTomorrowOrTotalStats({
            injector,
            service,
            translate,
            websocket,
            edge,
            config,
            energySource: "ConsumptionActivePower",
            totalEnergyChannel: new ChannelAddress("_sum", "ConsumptionActiveEnergy"),
            accentColor: ChartConstants.Colors.YELLOW,
            badgeTextColor: "var(--ion-color-warning-contrast)",
        });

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
                    customChartHeightPercentage: stats.length > 0 ? 70 : 100,
                },
            },
        ];

        if (stats.length > 0) {
            lines.push({
                type: "stats-line",
                stats,
            });
        }

        return {
            title: translate.instant("GENERAL.HISTORY"),
            lines,
            component: new EdgeConfig.Component(),
        };
    }

    protected override generateView(
        viewContext: Readonly<{ edge: Edge; config: EdgeConfig; translate: TranslateService }>,
    ): Promise<OeFormlyView> {
        return CommonConsumptionHistoryComponent.generateView(this.injector, viewContext.edge, viewContext.config);
    }
}
