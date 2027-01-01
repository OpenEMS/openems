import { Directive, effect, EffectRef, inject, Injector, OnDestroy, OnInit, signal, Type, untracked, } from "@angular/core";
import { FormGroup, ValidatorFn } from "@angular/forms";
import { IonInput, IonRange } from "@ionic/angular";
import { FormlyFieldConfig } from "@ngx-formly/core";
import { TranslateService } from "@ngx-translate/core";
import { combineLatest, from, Subject } from "rxjs";
import { filter, startWith, switchMap, take, takeUntil } from "rxjs/operators";
import { User } from "../../jsonrpc/shared";
import { RouteService } from "../../service/route/route.service";
import { UserService } from "../../service/user.service";
import { ChannelAddress, CurrentData, Edge, EdgeConfig, Service, Websocket } from "../../shared";
import { SharedModule } from "../../shared.module";
import { TIntRange } from "../../type/utility";
import { Icon } from "../../type/widget";
import { AssertionUtils } from "../../utils/assertions/assertions.utils";
import { FormUtils } from "../../utils/form/form.utils";
import { NumberUtils } from "../../utils/number/number-utils";
import { ObjectUtils } from "../../utils/object/object-utils";
import { TypeUtils } from "../../utils/type/type-utils";
import { AbstractModalLine } from "../modal/abstract-modal-line";
import { ButtonLabel } from "../modal/modal-button/modal-button";
import { TextIndentation } from "../modal/modal-line/modal-line";
import { NavigationService } from "../navigation/service/navigation.service";
import type { CardStyle } from "../oe-card/oe-card";
import { OeImageComponent } from "../oe-img/oe-img";
import type { OeLink } from "../oe-link/oe-link";
import { Stat } from "../stats/stats";
import { Converter } from "./converter";
import { DataService } from "./dataservice";
import { Filter } from "./filter";

@Directive()
export abstract class AbstractFormlyComponent<T = unknown> implements OnDestroy, OnInit {
    protected readonly fields = signal<FormlyFieldConfig[]>([]);
    protected readonly form = signal<FormGroup>(new FormGroup({}));
    protected readonly view = signal<OeFormlyView<T> | null>(null);
    protected readonly translate: TranslateService;
    protected readonly service: Service = inject(Service);
    protected readonly navigationService: NavigationService = inject(NavigationService);
    protected readonly routeService: RouteService = inject(RouteService);
    protected SKIP_COUNT: number = 2;
    protected dataService: DataService;
    protected formlyWrapper: "formly-field-modal" | "formly-field-navigation" | "formly-field-waiting-spinner" =
        "formly-field-modal";

    protected stopOnDestroy: Subject<void> = new Subject<void>();

    /** Skips next two currentData events */
    protected skipCurrentData: boolean = false;
    protected readonly injector: Injector = inject(Injector);
    private readonly viewRefresh = new Subject<void>();
    private subscription: EffectRef | null = null;
    private initEffect: EffectRef | null = null;

    constructor() {
        this.initializeView();

        this.translate = SharedModule.injector.get<TranslateService>(TranslateService);
        this.navigationService = SharedModule.injector.get<NavigationService>(NavigationService);
        const userService = SharedModule.injector.get<UserService>(UserService);
        this.dataService = inject(DataService);

        this.service.getCurrentEdge().then(async (edge) => {
            // Subscribe on channels only once
            edge.getConfig(this.service.websocket)
                .pipe(
                    filter((config) => !!config),
                    take(1),
                    takeUntil(this.stopOnDestroy),
                )
                .subscribe(() => this.subscribeChannels(this.service));

            combineLatest([
                edge.getConfig(this.service.websocket).pipe(filter((config) => !!config)),
                this.viewRefresh.pipe(startWith(undefined)),
            ])
                .pipe(
                    switchMap(([config]) =>
                        from(
                            Promise.resolve(
                                this.generateView({
                                    edge: edge,
                                    config: config,
                                    translate: this.translate,
                                    user: userService.currentUser(),
                                }),
                            ),
                        ),
                    ),
                    takeUntil(this.stopOnDestroy),
                )
                .subscribe((view) => {
                    this.view.set(view);
                    this.form.set(this.getFormGroup());
                    this.setFields(view, this.form(), this.service.websocket);
                    this.ngOnInit();
                });
        });

        this.initEffect = effect(() => {
            const isNavigationInitialized = this.navigationService.getIsInitialized();
            if (!isNavigationInitialized) {
                return;
            }
            this.ngOnInit();
        });
    }

    ngOnInit() {
        const view = this.view();
        this.navigationService.headerTitle.set({
            text: view?.headerTitle ?? (view?.useCiFont ? view.title : null),
            useCiFont: view?.headerTitle != null || (view?.useCiFont ?? false),
            icon: view?.useCiFont ? (view.icon ?? null) : null,
        });
    }

    public async ngOnDestroy() {
        const view = this.view();
        if (this.navigationService.headerTitle().text === (view?.headerTitle ?? view?.title)) {
            this.navigationService.headerTitle.set({ text: null });
        }
        this.initializeView();
        this.stopOnDestroy.next();
        this.stopOnDestroy.complete();
        this.viewRefresh.complete();
        this.subscription?.destroy();
        this.dataService?.unsubscribeFromChannels(await this.getChannelAddresses());
    }

    /**
     * Subscribes on passed channels
     *
     * @param service The service
     * @returns {Promise<void>} A Promise that resolves without a value.
     */
    public async subscribeChannels(service: Service): Promise<void> {
        const channelAddresses = await this.getChannelAddresses();
        const edge = await service.getCurrentEdge();
        AssertionUtils.assertIsDefined(edge);

        this.dataService.subscribeChannels(channelAddresses, edge);
        this.fetchCurrentData(service);
    }

    /**
     * Gets the current edge
     *
     * @returns {@link Edge} The current edge
     */
    protected getEdge(): Edge {
        const edge = this.service.currentEdge();
        AssertionUtils.assertIsDefined(edge);

        return edge;
    }

    /** Triggers a rebuild of the Formly view using the latest edge config. */
    protected refreshView(): void {
        untracked(() => this.viewRefresh.next());
    }

    /**
     * Gets the config from current edge
     *
     * @returns {@link EdgeConfig} The Config from the current Edge
     */
    protected getConfig(): EdgeConfig {
        const edge = this.getEdge();
        const config = edge.getCurrentConfig();
        AssertionUtils.assertIsDefined(config);

        return config;
    }

    /**
     * Gets the component from the route params
     *
     * @returns {@link EdgeConfig.Component} The Component from the route params
     */
    protected getComponent(): EdgeConfig.Component {
        const config = this.getConfig();
        const component = config.getComponentSafely(this.routeService.getRouteParam("componentId"));
        AssertionUtils.assertIsDefined(component);

        return component;
    }

    /**
     * Fetches currentdata
     *
     * @note skips 2 currentData events, because changes are not instantly applied
     * after a {@link UpdateComponentConfigRequest} that the new value is returned with the notification event: currentData
     *
     * @workaround still needed, due to no event returned after component update
     */
    protected async fetchCurrentData(service: Service) {
        let skipCount = 0;
        this.subscription = effect(
            () => {
                const val = this.dataService.currentValue();
                if (this.skipCurrentData && skipCount < this.SKIP_COUNT) {
                    skipCount++;
                    return;
                }

                this.skipCurrentData = false; // Reset after skipping 2 values
                service.stopSpinner("formly-field-modal");
                skipCount = 0;
                this.onCurrentData(val);
            },
            { injector: this.injector },
        );
    }

    /**
     * Called on every new data - executed on every currentData notification.
     *
     * @param currentData New data for the subscribed Channel-Addresses
     */
    protected onCurrentData(currentData: CurrentData) {}

    /**
     * Gets the ChannelAddresses that should be subscribed.
     *
     * @returns The channel addresses to subscribe
     */
    protected async getChannelAddresses(): Promise<ChannelAddress[]> {
        return [];
    }

    /**
     * Applys the formGroup changes
     *
     * @param fg The formGroup
     * @param service The service
     * @param websocket The websocket
     * @param component The current component
     * @param edge The edge
     * @note calls an {@link UpdateComponentConfigRequest} with the current componentId and the changed controls,
     * form control names resemble edge config properties, so they need to match
     */
    protected applyChanges(
        fg: FormGroup<any>,
        service: Service,
        websocket: Websocket,
        component: EdgeConfig.Component | null,
        edge: Edge | null,
    ) {
        AssertionUtils.assertIsDefined(component);
        AssertionUtils.assertIsDefined(edge);

        service.startSpinner("formly-field-modal");
        edge.updateComponentConfig(websocket, component.id, this.buildUpdateComponentArr(fg))
            .then(() => {
                service.toast(this.translate.instant("GENERAL.CHANGE_ACCEPTED"), "success");
            })
            .catch((reason) => {
                service.toast(this.translate.instant("GENERAL.CHANGE_FAILED") + "\n" + reason.error.message, "danger");
            })
            .finally(() => {
                this.skipCurrentData = true;
                fg.markAsPristine();
                service.stopSpinner("formly-field-modal");
            });
    }

    /**
     * Builds the update component array for the {@link Edge.updateComponentConfig} request.
     *
     * @param fg The form group
     * @returns The update component array
     */
    protected buildUpdateComponentArr(fg: FormGroup<any>): { name: string; value: any }[] {
        const updateComponentArray: { name: string; value: any }[] = [];
        for (const key in fg.controls) {
            const control = fg.controls[key];

            // Check if formControl-value didn't change
            if (control.pristine || FormUtils.isIgnoredFormControl(control)) {
                continue;
            }

            updateComponentArray.push({
                name: key,
                value: fg.value[key],
            });
        }
        return updateComponentArray;
    }

    /**
     * Collects the formGroup
     *
     * @note Every formControl resembles the corresponding edgeconfig property, so naming is important
     *
     * @tipp initialize {@link FormControl} with null, hides component dependent on this Formcontrol, till a non null/undefined is set
     */
    protected getFormGroup() {
        return new FormGroup({});
    }

    /**
     * Sets the form controls value to a boolean from a given channel.
     *
     * @param fg The formGroup
     * @param formControlName The form control name
     * @param currentData The current data
     * @param channel The channel value to retrieve
     */
    protected setFormControlSafelyWithBooleanChannel(
        fg: FormGroup,
        formControlName: string,
        currentData: CurrentData,
        channel: ChannelAddress | null,
    ): void {
        this.setFormControlSafelyWithChannel(fg, formControlName, currentData, channel, (value) =>
            NumberUtils.numberToBooleanOrElse(value, false),
        );
    }

    /**
     * Sets the formControls value to a given channel value
     *
     * @param fg The formGroup
     * @param formControlName The control name to change
     * @param currentData The current data
     * @param channel The channel to use
     */
    protected setFormControlSafelyWithChannel<T>(
        fg: FormGroup,
        formControlName: string,
        currentData: CurrentData,
        channel: ChannelAddress | null,
        converter: (value: any) => T | null = (value) => value,
    ): void {
        if (channel === null) {
            return;
        }

        const channelValue = currentData.allComponents[channel.toString()];
        const control = fg.controls[formControlName];
        if (this.skipCurrentData || fg.dirty || fg.touched || !channel || channelValue == null || control == null) {
            return;
        }

        const convertedChannelValue: T | null = converter(channelValue);

        const prevFormControlValue: T | null = FormUtils.findFormControlsValueSafely(fg, formControlName);
        const currFormControlValue: T | null = convertedChannelValue;

        if (currFormControlValue != null && prevFormControlValue !== currFormControlValue) {
            control.setValue(currFormControlValue);
            control.markAsPristine();
            this.form.set(fg);
        }
    }

    /**
     * Sets the formControls value to a given value
     *
     * @param fg The formGroup
     * @param formControlName The control name to change
     * @param value The value to set
     */
    protected setFormControlSafelyWithValue<T>(fg: FormGroup, formControlName: string, value: T | null): void {
        const control = fg.controls[formControlName];
        if (control == null) {
            return;
        }

        const prevFormControlValue: T | null = FormUtils.findFormControlsValueSafely(fg, formControlName);
        const currFormControlValue: T | null = value;

        if (currFormControlValue != null && prevFormControlValue !== currFormControlValue) {
            control.setValue(currFormControlValue);
            control.markAsPristine();
            this.form.set(fg);
        }
    }

    /** Initializes the view with empty lines and shows progress spinner. */
    private initializeView() {
        this.form.set(new FormGroup({}));
        this.fields.set([]);
        this.view.set({
            component: new EdgeConfig.Component(),
            lines: [],
            title: "",
        });
        this.setFields(this.view()!, this.form(), this.service.websocket, "formly-field-waiting-spinner");
    }

    private setFields(
        view: OeFormlyView<T>,
        fg: FormGroup,
        websocket: Websocket,
        formlyWrapper: "formly-field-modal" | "formly-field-navigation" | "formly-field-waiting-spinner" = this
            .formlyWrapper,
    ) {
        this.ngOnInit();
        this.fields.set([
            {
                fieldGroup: view.lines.map((el, index) => {
                    return {
                        props: {
                            attributes: {
                                title: view.title,
                                ...(view.helpKey != null
                                    ? {
                                          helpKey: view.helpKey as string | number,
                                      }
                                    : {}),
                            },
                            required: true,
                            options: [{ line: el, ...(view.useCiFont != null ? { useCiFont: view.useCiFont } : {}) }],
                        },
                        hooks: {
                            onInit: (field) => {
                                const disabledFn =
                                    el.type === "button-from-form-control-line" &&
                                    typeof el.button.disabled === "function"
                                        ? el.button.disabled
                                        : null;
                                const evaluateDynamicFields = (value: T) => {
                                    field.hide = el.hide?.(value) ?? false;
                                    if (
                                        el.nameCallback != null &&
                                        typeof el.nameCallback === "function" &&
                                        "name" in el
                                    ) {
                                        el.name = el.nameCallback(value);
                                    }
                                    if (disabledFn != null && el.type === "button-from-form-control-line") {
                                        el.button.disabled = disabledFn(value);
                                    }
                                };
                                // Evaluate immediately so fields are not all
                                // briefly visible/enabled before the first valueChanges fires.
                                evaluateDynamicFields(field.form?.value);
                                field.form?.valueChanges.subscribe((value) => {
                                    evaluateDynamicFields(value);
                                });
                                // formly's clearControl wipes control-level validators on every fields change;
                                // re-apply validators declared on the line. Done here (not via field key) so the
                                // control's initial value is not overwritten from the empty model.
                                if (
                                    ObjectUtils.hasKeysWithPropertyType(el, {
                                        validators: (v: unknown): v is ValidatorFn | ValidatorFn[] => Array.isArray(v),
                                        controlName: TypeUtils.isString,
                                    })
                                ) {
                                    const control = field.form?.get(el.controlName);
                                    control?.setValidators(el.validators);
                                    control?.updateValueAndValidity();
                                }
                            },
                        },
                    };
                }),
                className: "ion-full-height",
                wrappers: [formlyWrapper],
                props: {
                    attributes: {
                        title: view.title,
                        ...(view.icon != null && view.icon.name != null ? { icon: view.icon.name as string } : {}),
                        ...(view.helpKey != null ? { helpKey: view.helpKey as string | number } : {}),
                    },
                    required: true,
                    options: [
                        {
                            lines: view.lines,
                            component: view.component,
                            ...(view.icon != null
                                ? {
                                      icon: {
                                          size: view.icon.size,
                                          color: view.icon.color,
                                      },
                                  }
                                : {}),
                            ...(view.useCiFont != null ? { useCiFont: view.useCiFont } : {}),
                            ...(view.tourId != null ? { tourId: view.tourId } : {}),
                        },
                    ],
                    onSubmit: (fg: FormGroup) => {
                        this.applyChanges(fg, this.service, websocket, view.component ?? null, view.edge ?? null);
                    },
                },
            },
        ]);
    }

    /**
     * Generate the View.
     *
     * @param config The Edge-Config
     * @param role The Role of the User for this Edge
     * @param translate The Translate-Service
     */
    protected abstract generateView(viewContext: ViewContext): Promise<OeFormlyView<T>> | OeFormlyView<T>;
}

export type ViewContext = Readonly<{
    edge: Edge;
    config: EdgeConfig;
    translate: TranslateService;
    user: User | null;
}>;

export type OeFormlyView<T = unknown> = {
    title: string;
    /** Title for the app header, if it differs from `title`; `title` then stays in the page content */
    headerTitle?: string;
    lines: OeFormlyField<T>[];
    useCiFont?: boolean;
    helpKey?: string | null;
    tourId?: string | null;
    icon?: Icon;
    component?: EdgeConfig.Component | null;
    edge?: Edge;
};

export type OeFormlyField<T = any> = (
    | OeFormlyField.ImageLine
    | OeFormlyField.InfoLine
    | OeFormlyField.Item
    | OeFormlyField.InputLine
    | OeFormlyField.SelectLine
    | OeFormlyField.ToggleLine
    | OeFormlyField.CardLine
    | OeFormlyField.ChildrenLine
    | OeFormlyField.NameLine
    | OeFormlyField.ChannelLine
    | OeFormlyField.TimeLine
    | OeFormlyField.DateTimeLine
    | OeFormlyField.HorizontalLine
    | OeFormlyField.ComponentLine
    | OeFormlyField.ReorderGroupLine
    | OeFormlyField.WeekdayCheckboxLine
    | OeFormlyField.ValueFromChannelsLine
    | OeFormlyField.ValueFromFormControlLine
    | OeFormlyField.ButtonFromFormControlLine<T>
    | OeFormlyField.ButtonsFromFormControlLine
    | OeFormlyField.RangeButtonFromFormControlLine
    | OeFormlyField.DualKnobRangeButtonFromFormControlLine
    | OeFormlyField.RadioButtonsFromFormControlLine
    | OeFormlyField.PercentageBarFromFormControlLine
    | OeFormlyField.ValueLine
    | OeFormlyField.ButtonLine
    | OeFormlyField.ToggleLineWithValue<T>
    | OeFormlyField.Advanced.ElectricityMeter
    | OeFormlyField.Advanced.EssChargerLine
    | OeFormlyField.Advanced.AdvancedStatsLine
) & {
    hide?: (field: T) => boolean;
    /** Executes a applyable if according name field exists for this line type */
    nameCallback?: (field: T) => string;
    style?: AbstractModalLine["lineStyle"];
    cssClass?:
        | "ion-padding-top"
        | "ion-padding-bottom"
        | "ion-padding-left"
        | "ion-padding-right"
        | "ion-text-font-style-italic"
        | "ion-padding-top-triple"
        | "ion-font-size-smaller"
        | string;
    leftColumnWidth?: TIntRange<0, 101>;
    /** CSS class to apply to the wrapper component of this line */
    componentWrapperCssClass?: string;
};

export namespace OeFormlyField {
    export type ButtonLine = {
        type: "button-line";
        name?: string;
        button: Pick<ButtonLabel, "callback" | "icon" | "name" | "disabled">;
    };
    export namespace Advanced {
        export type ElectricityMeter = {
            type: "advanced-electricity-meter-line";
            component: EdgeConfig.Component;
        };
        export type EssChargerLine = {
            type: "advanced-ess-charger-line";
            component: EdgeConfig.Component;
        };

        export type AdvancedStatsLine = {
            type: "stats-line";
            stats: Stat[];
        };
    }

    export type InfoLine = {
        type: "info-line";
        name?: string | { text: string; lineStyle?: string }[];
        html?: string;
        customClass?: string;
        icon?: Icon;
        lineStyle?: string;
        link?: OeLink;
    };

    export type CardLine = {
        type: "card-line";
        text?: string;
        html?: string;
        icon?: Icon;
        cardStyle?: CardStyle;
        link?: OeLink;
        componentWrapperCssClass?: string;
    };

    export type ImageLine = {
        type: "image-line";
        img: OeImageComponent["img"];
    };

    export type ComponentLine<T = unknown> = {
        type: "component-line";
        component: Type<T>;
        inputs?: Record<string, unknown>;
    };

    export type ReorderGroupLine = {
        type: "reorder-group-line";
        controlName: string;
        items: { value: string; label: string }[];
    };

    export type Item = {
        type: "item";
        channel: string;
        filter?: (value: number | null) => boolean;
        converter?: (value: number | null) => string;
    };

    export type ChildrenLine = {
        type: "children-line";
        name:
            /* actual name string */
            | string
            | /* name string derived from channel value */ {
                  channel: ChannelAddress;
                  converter: Converter;
              };
        indentation?: TextIndentation;
        children: Item[];
    } & { filter: (value: number | null) => boolean; channel: ChannelAddress };

    export type ChannelLine = {
        type: "channel-line";
        name: /* actual name string */ string | /* name string derived from channel value */ Converter;
        channel: string;
        filter?: (value: number | null) => boolean;
        converter?: (value: number | null) => string;
        indentation?: TextIndentation;
    };

    export type ValueFromChannelsLine = {
        type: "value-from-channels-line";
        name?:
            | string
            | {
                  channel: ChannelAddress | null;
                  converter: (value: number | string | null) => string;
              };
        nameCallback?: (data: CurrentData) => string;
        value: (data: CurrentData) => string | null;
        channelsToSubscribe: ChannelAddress[];
        indentation?: TextIndentation;
        filter?: (currentData: CurrentData) => boolean;

        /** Displays the value without a given name in one line */
        singleLine?: boolean;
    };

    export type ButtonsFromFormControlLine = {
        type: "buttons-from-form-control-line";
        controlName: string;
        buttons: ButtonLabel[];
        name?: string;
    };

    export type ButtonFromFormControlLine<T = any> = {
        type: "button-from-form-control-line";
        name: string;
        button: Omit<ButtonLabel, "disabled"> & {
            disabled?: boolean | ((field: T) => boolean);
        };
    };

    export type RadioButtonsFromFormControlLine = {
        type: "radio-buttons-from-form-control-line";
        name: string;
        controlName: string;
        buttons: ButtonLabel[];
    };

    export type RangeLineProperties = Partial<{
        tickMin: number;
        tickMax: number;
        tickMaxControlName?: string;
        tickFormatter?: IonRange["pinFormatter"];
        unit: "H" | string;
        keepValue?: boolean; // keeps the value as is without conversion (e.g. / 1000 for kWh or kW)
        step?: number;
        pinFormatter: IonRange["pinFormatter"];
        label?: IonRange["label"];
        snaps?: boolean;
    }>;

    export type RangeButtonFromFormControlLine = {
        type: "range-button-from-form-control-line";
        controlName: string;
        properties: RangeLineProperties;
    };

    export type DualKnobRangeButtonFromFormControlLine = {
        type: "dual-knob-range-button-from-form-control-line";
        lowerControlName: string;
        upperControlName: string;
        properties: RangeLineProperties & { dualKnobs: true };
    };

    export type ValueFromFormControlLine = {
        type: "value-from-form-control-line";
        controlName: string;
        name: string;
        converter?: Converter;
    };

    export type ValueLine = {
        type: "value-line";
        name: string;
        value: string;
        converter: Converter;
    };

    export type HorizontalLine = {
        type: "horizontal-line";
    };
    export type NameLine = {
        type: "name-line";
        name: string | { channel: ChannelAddress; converter: (value: any) => string };
        filter?: Filter;
        componentCssClass?: string;
    };

    export type PercentageBarFromFormControlLine = {
        type: "percentage-bar-line";
        controlName: string;
    };

    export type ToggleLine = {
        type: "toggle-line";
        name: string;
        controlName: string;
    };

    export type ToggleLineWithValue<T> = {
        type: "toggle-line-with-formcontrol-value";
        name: string;
        controlName: string;
        togglePrefix: (value: T) => string;
    };

    export type InputLine = {
        type: "input-line";
        name: string;
        controlName: string;
        properties: {
            unit: string;
            type?: IonInput["type"];
        };
        /**
         * Validators applied to the formControl. Declared on the line (not only on the FormControl) because formly's
         * clearControl wipes control-level validators on every fields change; setFields re-applies them in onInit.
         */
        validators?: ValidatorFn[];
    };

    export type SelectLine = {
        type: "select-line";
        name: string;
        controlName: string;
        options: { value: string; name: string }[];
    };

    export type WeekdayCheckboxLine = {
        type: "weekday-checkbox-line";
    };

    export type TimeLine = {
        type: "time-line";
        name: string;
        controlName: string;
        minuteValues?: string;
    };

    export type DateTimeLine = {
        type: "date-time-line";
        controlName: string;
        label: (controlValue: number | string | null) => string;
        defaultLabel?: string;
        /** Indicates whether only future values are allowed to be set */
        onlyFutureValuesAllowed?: boolean;
    };
}

export namespace OeFormlyAdvancedFields {
    export const SECTION_TITLE_LINE = (name: string, style: OeFormlyField["style"] = {}): OeFormlyField => ({
        type: "name-line",
        name,
        style: {
            ...style,
            name: {
                color: "var(--ion-text-color-secondary)",
                fontWeight: "600",
                fontSize: "small",
                textTransform: "uppercase",
                ...style?.name,
            },
        },
        componentCssClass: "ion-display-block ion-padding-top",
    });
}
