import { CommonModule } from "@angular/common";
import { ChangeDetectionStrategy, Component, inject } from "@angular/core";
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
import { ChannelAddress, Edge, EdgeConfig } from "src/app/shared/shared";
import { AssertionUtils } from "src/app/shared/utils/assertions/assertions.utils";
import { ControllerChpChartComponent } from "../chart/chart";

@Component({
    selector: "oe-controller-chp-history",
    templateUrl: "../../../../../../shared/components/formly/formly-field-modal/template.html",
    standalone: true,
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [CommonModule, IonicModule, ReactiveFormsModule, FormlyModule, TranslateModule, ComponentsBaseModule],
})
export class ControllerChpHistoryComponent extends AbstractFormlyComponent {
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

    protected override async generateView(
        viewContext: Readonly<{ edge: Edge; config: EdgeConfig; translate: TranslateService }>,
    ): Promise<OeFormlyView<unknown>> {
        const component = viewContext.config.getComponentSafely(this.componentId) ?? this.getComponent();
        AssertionUtils.assertIsDefined(component);

        const statsChannels: HistoryStatChannel[] = [
            {
                name: viewContext.translate.instant("EDGE.HISTORY.ACTIVE_DURATION"),
                address: new ChannelAddress(component.id, "CumulatedActiveTime"),
            },
        ];
        const stats = await HistoryStatsComponent.loadStats(
            this.service,
            statsChannels,
            this.service.historyPeriod.value,
        );

        const lines: OeFormlyField[] = [
            {
                type: "component-line",
                component: PickDateStandaloneComponent,
            },
            {
                type: "component-line",
                component: ControllerChpChartComponent,
                inputs: {
                    isOnlyChart: true,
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

        return {
            title: component.alias,
            helpKey: "REDIRECT.CONTROLLER_CHP_SOC",
            lines,
            component,
        };
    }
}
