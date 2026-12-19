import { Component, inject, Injector } from "@angular/core";
import { FormControl, FormGroup } from "@angular/forms";
import { FormlyModule } from "@ngx-formly/core";
import { TranslateService } from "@ngx-translate/core";

import { CommonUiModule } from "src/app/shared/common-ui.module";
import { NavigationService } from "src/app/shared/components/navigation/service/navigation.service";
import { JsCalendar } from "src/app/shared/components/schedule/js-calendar-task";
import { TaskService } from "src/app/shared/components/schedule/task-service";
import { Converter } from "src/app/shared/components/shared/converter";
import { DataService } from "src/app/shared/components/shared/dataservice";
import { AbstractFormlyComponent, OeFormlyAdvancedFields, OeFormlyField, OeFormlyView, } from "src/app/shared/components/shared/oe-formly-component";
import { JsonRpcUtils } from "src/app/shared/jsonrpc/jsonrpcutils";
import { ChannelAddress, Edge, EdgeConfig, Service, Websocket } from "src/app/shared/shared";
import { Language } from "src/app/shared/type/language";
import { Role } from "src/app/shared/type/role";
import { AssertionUtils } from "src/app/shared/utils/assertions/assertions.utils";
import { FormUtils } from "src/app/shared/utils/form/form.utils";
import { LiveDataService } from "../../../../livedataservice";
import { CommonGridBuyLimitScheduleComponent } from "./buy-limit";
import { GridLimitPayload } from "./grid-limit-payload";
import cz from "./i18n/cz.json";
import de from "./i18n/de.json";
import en from "./i18n/en.json";
import es from "./i18n/es.json";
import fr from "./i18n/fr.json";
import ja from "./i18n/ja.json";
import lt from "./i18n/lt.json";
import nl from "./i18n/nl.json";
import sv from "./i18n/sv.json";

type SettingsViewModel = {
    [CommonGridBuyLimitHomeComponent.SOFT_FALLBACK]: number | null;
    [CommonGridBuyLimitHomeComponent.SHOULD_CONFIGURE_POWER_LIMIT]: boolean | null;
};

type GridLimitTaskPayload = NonNullable<GridLimitPayload["value"]>;
@Component({
    selector: "oe-common-grid-buy-limit",
    templateUrl: "../../../../../../shared/components/formly/formly-field-modal/template.html",
    imports: [CommonUiModule, FormlyModule],
    providers: [{ provide: DataService, useClass: LiveDataService }],
})
export class CommonGridBuyLimitHomeComponent extends AbstractFormlyComponent<SettingsViewModel> {
    public static readonly SOFT_FALLBACK: string = "fallback-limit";
    public static readonly SHOULD_CONFIGURE_POWER_LIMIT: string = "should-configure-power-limit";

    protected override formlyWrapper: "formly-field-modal" | "formly-field-navigation" = "formly-field-navigation";

    private readonly taskService = inject(TaskService);

    constructor() {
        super();
        Language.normalizeAdditionalTranslationFiles({
            cs: cz,
            de: de,
            en: en,
            es: es,
            fr: fr,
            ja: ja,
            lt: lt,
            nl: nl,
            sv: sv,
        }).then((translations) => {
            for (const { lang, translation, shouldMerge } of translations) {
                this.translate.setTranslation(lang, translation, shouldMerge);
            }
        });
    }

    public static getFormlyGeneralView(edge: Edge, injector: Injector): OeFormlyView<SettingsViewModel> {
        const translate = injector.get(TranslateService);

        const navigateToAppCenterMetaUpdate = () => {
            const navigationService = injector.get(NavigationService);
            navigationService.navigateAbsoluteById("grid-update-meta");
        };
        const hideExpression = (field: SettingsViewModel) =>
            field[CommonGridBuyLimitHomeComponent.SHOULD_CONFIGURE_POWER_LIMIT] == false;
        const fontBoldStyle = { name: { fontWeight: "600", fontSize: "medium" } };

        const lines: OeFormlyField<SettingsViewModel>[] = [
            OeFormlyAdvancedFields.SECTION_TITLE_LINE(translate.instant("GRID_BUY_LIMIT.TITLE")),
            {
                type: "channel-line",
                channel: new ChannelAddress("_meta", "_PropertyGridConnectionPointFuseLimit").toString(),
                name: translate.instant("GRID_BUY_LIMIT.FUSE_LIMIT"),
                converter: Converter.CURRENT_TO_AMPERE,
                style: fontBoldStyle,
                componentWrapperCssClass: "ion-margin-left",
            },
            {
                type: "card-line",
                text: translate.instant("GRID_BUY_LIMIT.FUSE_LIMIT_INFO"),
                icon: { name: "oe-info", size: "large", color: "primary" },
                link: {
                    text: translate.instant("GRID_BUY_LIMIT.TO_SYSTEM_SETTINGS"),
                    callback: navigateToAppCenterMetaUpdate,
                },
                componentWrapperCssClass: "ion-margin-left",
                style: { name: "text-align", value: "right" },
                hide: () => !edge.roleIsAtLeast(Role.INSTALLER),
            },
            {
                type: "toggle-line",
                controlName: CommonGridBuyLimitHomeComponent.SHOULD_CONFIGURE_POWER_LIMIT,
                name: translate.instant("GRID_BUY_LIMIT.IS_THERE_A_LIMIT"),
                style: fontBoldStyle,
                componentWrapperCssClass: "ion-margin-left",
            },
            {
                type: "input-line",
                controlName: CommonGridBuyLimitHomeComponent.SOFT_FALLBACK,
                name: translate.instant("GENERAL.POWER"),
                properties: {
                    unit: "W",
                    type: "number",
                },
                validators: [FormUtils.Validations.minValidatorFn(1, "GRID_BUY_LIMIT.MIN_LIMIT_ERROR")],
                style: fontBoldStyle,
                componentWrapperCssClass: "ion-margin-left-double",
                hide: hideExpression,
            },
            {
                type: "card-line",
                text: translate.instant("META.INDIVIDUAL_PERFORMANCE_LIMIT_INFO"),
                icon: { name: "oe-info", size: "large", color: "primary" },
                componentWrapperCssClass: "ion-margin-left",
                style: { name: "text-align", value: "right" },
                hide: hideExpression,
            },
            {
                type: "name-line",
                name: translate.instant("GRID_BUY_LIMIT.TIME_DEPENDENT_LIMIT"),
                hide: hideExpression,
                style: fontBoldStyle,
                cssClass: "ion-font-size-smaller",
                componentWrapperCssClass: "ion-margin-left-double",
            },
            {
                type: "component-line",
                component: CommonGridBuyLimitScheduleComponent,
                inputs: {
                    componentId: "_meta",
                    taskFilter: (task: JsCalendar.Task<Record<string, unknown>>): boolean => task.duration !== "PT24H",
                },
                componentWrapperCssClass: "ion-padding-left",
                hide: hideExpression,
            },
        ];
        return {
            title: translate.instant("GRID_BUY_LIMIT.TITLE"),
            useCiFont: true,
            lines: lines,
            component: new EdgeConfig.Component("_meta"),
        };
    }

    protected override async generateView() {
        const edge = this.service.currentEdge();
        const config = edge.getCurrentConfig();
        await this.taskService.fetchTasks<GridLimitTaskPayload>("_meta");
        AssertionUtils.assertIsDefined(config);

        return CommonGridBuyLimitHomeComponent.getFormlyGeneralView(edge, this.injector);
    }

    protected override getFormGroup(): FormGroup {
        const edge = this.service.currentEdge();
        const config = edge.getCurrentConfig();
        AssertionUtils.assertIsDefined(config);

        const staticGridBuySoftLimit = config.getPropertyFromComponentId<number | null>(
            "_meta",
            "staticGridBuySoftLimit",
        );
        const tasks: JsCalendar.Task<GridLimitTaskPayload>[] =
            this.taskService.getTasks<GridLimitTaskPayload>("_meta")();
        const softFallback =
            staticGridBuySoftLimit != null && staticGridBuySoftLimit >= 0 ? staticGridBuySoftLimit : null;
        const isLimitConfigured = tasks.length > 0 || softFallback != null;

        return new FormGroup({
            [CommonGridBuyLimitHomeComponent.SHOULD_CONFIGURE_POWER_LIMIT]: new FormControl(isLimitConfigured),
            [CommonGridBuyLimitHomeComponent.SOFT_FALLBACK]: new FormControl<number | null>(softFallback),
        });
    }

    protected override async applyChanges(
        fg: FormGroup,
        service: Service,
        websocket: Websocket,
        _component: EdgeConfig.Component | null,
        _edge: Edge | null,
    ): Promise<void> {
        fg.markAllAsTouched();
        if (fg.invalid) {
            return;
        }

        const isToggleOn =
            FormUtils.findFormControlsValueSafely<boolean>(
                fg,
                CommonGridBuyLimitHomeComponent.SHOULD_CONFIGURE_POWER_LIMIT,
            ) ?? false;
        const buyLimitControlValue = FormUtils.findFormControlsValueSafely<number>(
            fg,
            CommonGridBuyLimitHomeComponent.SOFT_FALLBACK,
        );

        const properties: { name: string; value: number | string }[] = [
            { name: "staticGridBuySoftLimit", value: isToggleOn ? (buyLimitControlValue ?? -1) : -1 },
        ];

        const tasks: JsCalendar.Task<GridLimitTaskPayload>[] = isToggleOn
            ? []
            : await this.taskService.fetchTasks<GridLimitTaskPayload>("_meta");

        const [err] = await JsonRpcUtils.handle(
            Promise.all([
                service.currentEdge().updateAppConfig(websocket, "_meta", properties),
                this.taskService.deleteTasks(
                    "_meta",
                    tasks.map((el) => el.uid).filter((uid): uid is string => uid != null),
                ),
            ]),
        );

        if (err) {
            service.toast(
                this.translate.instant("EDGE.CONFIG.APP.FAIL_UPDATE", { error: err.message || err }),
                "danger",
            );
            return;
        }

        service.toast(this.translate.instant("EDGE.CONFIG.APP.SUCCESS_UPDATE"), "success");
    }
}
