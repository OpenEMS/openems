import { CommonModule } from "@angular/common";
import { ChangeDetectionStrategy, Component, Injector } from "@angular/core";
import { ReactiveFormsModule } from "@angular/forms";
import { IonicModule } from "@ionic/angular";
import { FormlyModule } from "@ngx-formly/core";
import { TranslateService } from "@ngx-translate/core";
import { Converter } from "src/app/shared/components/shared/converter";
import { DataService } from "src/app/shared/components/shared/dataservice";
import { AbstractFormlyComponent, OeFormlyField, OeFormlyView, } from "src/app/shared/components/shared/oe-formly-component";
import { ChannelAddress, CurrentData, EdgeConfig } from "src/app/shared/shared";
import { Mode } from "src/app/shared/type/general";
import { AssertionUtils } from "src/app/shared/utils/assertions/assertions.utils";
import { environment } from "src/environments";
import { LiveDataService } from "../../../../livedataservice";
import { SharedControllerIoHeatingElement } from "../shared/shared";
import { HeatingElementComponent } from "../util/utils";

@Component({
    selector: "oe-controller-io-heating-element-home",
    templateUrl: "../../../../../../shared/components/formly/formly-field-modal/template.html",
    standalone: true,
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [CommonModule, IonicModule, ReactiveFormsModule, FormlyModule],
    providers: [{ provide: DataService, useClass: LiveDataService }],
})
export class ControllerIoHeatingElementHomeComponent extends AbstractFormlyComponent {
    protected override formlyWrapper: "formly-field-modal" | "formly-field-navigation" = "formly-field-navigation";

    public static async generateView(
        injector: Injector,
        component: EdgeConfig.Component,
        mode: Mode,
        config: EdgeConfig,
    ): Promise<OeFormlyView> {
        const translate = injector.get(TranslateService);
        const lines = this.buildLiveLines(translate, component, mode, config);

        return {
            title: component.alias,
            helpKey: "REDIRECT.CONTROLLER_IO_HEATING_ELEMENT",
            lines,
            component,
        };
    }

    private static buildLiveLines(
        translate: TranslateService,
        component: EdgeConfig.Component,
        mode: Mode,
        config: EdgeConfig,
    ): OeFormlyField[] {
        const convertMode = HeatingElementComponent.createModeLabelConverter(translate);
        const consumptionMeter = config?.getComponentFromOtherComponentsProperty(component.id, "meter.id") ?? null;
        const convertRunState = Converter.CONVERT_HEATING_ELEMENT_RUNSTATE(translate);

        const lines: OeFormlyField[] = [
            {
                type: "image-line",
                img: {
                    url: environment.icons.COMPONENT.HEATING_ELEMENT,
                    width: 20,
                    height: 20,
                    color: "var(--ion-color-svg)",
                    style: {
                        maxWidth: "20rem",
                        justifySelf: "center",
                        paddingBottom: "var(--ion-padding)",
                    },
                },
            },
            {
                type: "value-from-channels-line",
                name: translate.instant("GENERAL.MODE"),
                channelsToSubscribe: [new ChannelAddress(component.id, "_PropertyMode")],
                value: (data: CurrentData) => convertMode(data.allComponents[`${component.id}/_PropertyMode`]),
            },
            {
                type: "value-from-channels-line",
                name: translate.instant("GENERAL.STATE"),
                channelsToSubscribe: [new ChannelAddress(component.id, "Status")],
                value: (data: CurrentData) => convertRunState(data.allComponents[`${component.id}/Status`]),
            },
        ];

        if (mode !== Mode.MANUAL_OFF) {
            lines.push({
                type: "value-from-channels-line",
                name: translate.instant("EDGE.INDEX.WIDGETS.HEATINGELEMENT.ACTIVE_LEVEL"),
                channelsToSubscribe: [new ChannelAddress(component.id, "Level")],
                value: (data: CurrentData) => `Level ${data.allComponents[`${component.id}/Level`]}`,
            });
        }

        if (consumptionMeter) {
            lines.push({
                type: "channel-line",
                name: translate.instant("EDGE.INDEX.WIDGETS.HEATINGELEMENT.HEATING_POWER"),
                channel: consumptionMeter.id + "/ActivePower",

                converter: Converter.POWER_IN_KILO_WATT,
            });
        }

        if (component.properties["hasWaterThermometer"] === true) {
            lines.push(
                {
                    type: "channel-line",
                    name: translate.instant("EDGE.INDEX.WIDGETS.HEATINGELEMENT.WATER_ACTUAL"),
                    channel: component.id + "/WaterActual",
                    converter: Converter.TEMPERATURE_IN_DEGREES,
                },
                {
                    type: "channel-line",
                    name: translate.instant("EDGE.INDEX.WIDGETS.HEATINGELEMENT.WATER_TARGET"),
                    channel: component.id + "/WaterTarget",
                    converter: Converter.TEMPERATURE_IN_DEGREES,
                },
            );
        }

        return lines;
    }

    protected override async generateView(): Promise<OeFormlyView> {
        const component = this.getComponent();
        const config = this.getConfig();
        AssertionUtils.assertIsDefined(component);
        const mode = component.properties.mode;
        return await ControllerIoHeatingElementHomeComponent.generateView(this.injector, component, mode, config);
    }

    protected override async getChannelAddresses(): Promise<ChannelAddress[]> {
        const component = this.getComponent();
        return SharedControllerIoHeatingElement.getChannelAddresses(component);
    }
}
