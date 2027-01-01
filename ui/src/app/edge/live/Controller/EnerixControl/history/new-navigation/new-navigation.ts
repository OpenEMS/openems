import { ChangeDetectionStrategy, Component } from "@angular/core";
import { ReactiveFormsModule } from "@angular/forms";
import { IonicModule } from "@ionic/angular";
import { FormlyModule } from "@ngx-formly/core";
import { TranslateService } from "@ngx-translate/core";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { ComponentsBaseModule } from "src/app/shared/components/components.module";
import { PickDateStandaloneComponent } from "src/app/shared/components/pickdate/pickdate-standalone";
import { PickdateComponentModule } from "src/app/shared/components/pickdate/pickdate.module";
import { AbstractFormlyComponent, OeFormlyView } from "src/app/shared/components/shared/oe-formly-component";
import { HistoryStatChannel, HistoryStatsComponent } from "src/app/shared/components/stats/history-stats";
import { ChannelAddress, Edge, EdgeConfig } from "src/app/shared/shared";
import { AssertionUtils } from "src/app/shared/utils/assertions/assertions.utils";
import { EnerixControlChartComponent } from "../chart/chart";

@Component({
    selector: "oe-controller-enerix-control-history",
    templateUrl: "../../../../../../shared/components/formly/formly-field-modal/template.html",
    standalone: true,
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [
        CommonUiModule,
        ComponentsBaseModule,
        IonicModule,
        ReactiveFormsModule,
        FormlyModule,
        PickdateComponentModule,
    ],
})
export class ControllerEnerixControlHistoryComponent extends AbstractFormlyComponent {
    protected override formlyWrapper: "formly-field-modal" | "formly-field-navigation" = "formly-field-navigation";

    protected override generateView(
        viewContext: Readonly<{ edge: Edge; config: EdgeConfig; translate: TranslateService }>,
    ): OeFormlyView<unknown> {
        const component = this.getComponent();
        AssertionUtils.assertIsDefined(component);

        const statsChannels: HistoryStatChannel[] = [
            {
                name: viewContext.translate.instant("EDGE.INDEX.WIDGETS.ENERIX_CONTROL.NO_DISCHARGE"),
                address: new ChannelAddress(component.id, "CumulatedNoDischargeTime"),
                hideWhenZero: true,
            },
            {
                name: viewContext.translate.instant("EDGE.INDEX.WIDGETS.ENERIX_CONTROL.NO_OVERWRITE"),
                address: new ChannelAddress(component.id, "CumulatedInactiveTime"),
                hideWhenZero: true,
            },
            {
                name: viewContext.translate.instant("EDGE.INDEX.WIDGETS.ENERIX_CONTROL.CHARGE_FROM_GRID"),
                address: new ChannelAddress(component.id, "CumulatedChargeFromGridTime"),
                hideWhenZero: true,
            },
        ];

        return {
            title: component.alias,
            helpKey: "REDIRECT.CONTROLLER_CLEVER_PV",
            lines: [
                {
                    type: "component-line",
                    component: PickDateStandaloneComponent,
                },
                {
                    type: "component-line",
                    component: EnerixControlChartComponent,
                    inputs: {
                        isOnlyChart: true,
                        component,
                        customChartHeightPercentage: 60,
                    },
                },
                {
                    type: "component-line",
                    component: HistoryStatsComponent,
                    inputs: {
                        channels: statsChannels,
                    },
                },
            ],
            component,
        };
    }
}
