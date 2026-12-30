import { TranslateService } from "@ngx-translate/core";
import { environment } from "src/environments";
import { ChannelAddress } from "../../shared";
import { TEnumKeys } from "../../type/utility";
import { WidgetFactory } from "../../type/widget";
import { Widgets } from "../../type/widgets";
import { ArrayUtils } from "../../utils/array/array.utils";
import { ObjectUtils } from "../../utils/object/object-utils";
import { Edge } from "./edge";

export interface CategorizedComponents {
    category: {
        title: string;
        icon: string;
    };
    components: EdgeConfig.Component[];
}

export interface CategorizedFactories {
    category: {
        title: string;
        icon: string;
    };
    factories: EdgeConfig.Factory[];
}

export class EdgeConfig {
    /** Component-ID -> Component. */
    public readonly components: { [id: string]: EdgeConfig.Component } = {};

    /** Factory-PID -> OSGi Factory. */
    public readonly factories: { [id: string]: EdgeConfig.Factory } = {};

    /** Nature-PID -> Component-IDs. */
    public readonly natures: { [id: string]: EdgeConfig.Nature } = {};

    /** UI-Widgets. */
    public widgets: Widgets = new Widgets([], []);

    constructor(edge: Edge, source?: EdgeConfig, blockRefresh: boolean = false) {
        if (source) {
            this.mergeComponents(source.components);
            this.factories = environment.CLEANED_FACTORIES(source);
        }

        if (!blockRefresh) {
            this.refresh(edge);
        }
    }

    /** Lists all available Factories, grouped by category. */
    public static listAvailableFactories(
        factories: { [id: string]: EdgeConfig.Factory },
        translate: TranslateService,
    ): CategorizedFactories[] {
        const allFactories: CategorizedFactories[] = [
            {
                category: { title: translate.instant("SETTINGS.CATEGORY.TITLE.SIMULATORS"), icon: "flask-outline" },
                factories: Object.entries(factories)
                    .filter(([factory]) => factory.startsWith("Simulator."))
                    .map((e) => e[1]),
            },
            {
                category: { title: translate.instant("SETTINGS.CATEGORY.TITLE.METER"), icon: "speedometer-outline" },
                factories: [
                    EdgeConfig.getFactoriesByNature(factories, "io.openems.edge.meter.api.SymmetricMeter"), // TODO replaced by ElectricityMeter
                    EdgeConfig.getFactoriesByNature(
                        factories,
                        "io.openems.edge.meter.api.ElectricityMeter",
                        "io.openems.edge.evcs.api.Evcs",
                    ),
                    EdgeConfig.getFactoriesByNature(factories, "io.openems.edge.ess.dccharger.api.EssDcCharger"),
                ].flat(2),
            },
            {
                category: {
                    title: translate.instant("SETTINGS.CATEGORY.TITLE.STORAGE_SYSTEMS"),
                    icon: "battery-charging-outline",
                },
                factories: [
                    EdgeConfig.getFactoriesByNature(factories, "io.openems.edge.ess.api.SymmetricEss"),
                    EdgeConfig.getFactoriesByNature(factories, "io.openems.edge.battery.api.Battery"),
                    EdgeConfig.getFactoriesByNature(
                        factories,
                        "io.openems.edge.batteryinverter.api.ManagedSymmetricBatteryInverter",
                    ),
                ].flat(2),
            },
            {
                category: {
                    title: translate.instant("SETTINGS.CATEGORY.TITLE.STORAGE_SYSTEM_CONTROL"),
                    icon: "options-outline",
                },
                factories: [
                    EdgeConfig.getFactoriesByIdsPattern(factories, [
                        /Controller\.Asymmetric.*/,
                        /Controller\.Ess.*/,
                        /Controller\.Symmetric.*/,
                    ]),
                ].flat(2),
            },
            {
                category: {
                    title: translate.instant("SETTINGS.CATEGORY.TITLE.EV_CHARGING_STATION"),
                    icon: "car-outline",
                },
                factories: [
                    EdgeConfig.getFactoriesByNature(factories, "io.openems.edge.evcs.api.Evcs"),
                    EdgeConfig.getFactoriesByNature(factories, "io.openems.edge.evse.api.chargepoint.EvseChargePoint"),
                    EdgeConfig.getFactoriesByNature(
                        factories,
                        "io.openems.edge.evse.api.electricvehicle.EvseElectricVehicle",
                    ),
                ].flat(2),
            },
            {
                category: {
                    title: translate.instant("SETTINGS.CATEGORY.TITLE.EV_CHARGING_STATION_CONTROL"),
                    icon: "options-outline",
                },
                factories: [
                    EdgeConfig.getFactoriesByIds(factories, [
                        "Controller.Evcs",
                        "Evse.Controller.Single",
                        "Evse.Controller.Cluster",
                    ]),
                ].flat(2),
            },
            {
                category: { title: translate.instant("SETTINGS.CATEGORY.TITLE.IOS"), icon: "log-in-outline" },
                factories: [
                    EdgeConfig.getFactoriesByNature(factories, "io.openems.edge.io.api.DigitalOutput"),
                    EdgeConfig.getFactoriesByNature(factories, "io.openems.edge.io.api.DigitalInput"),
                ].flat(2),
            },
            {
                category: { title: translate.instant("SETTINGS.CATEGORY.TITLE.IO_CONTROL"), icon: "options-outline" },
                factories: [
                    EdgeConfig.getFactoriesByIds(factories, [
                        "Controller.IO.ChannelSingleThreshold",
                        "Controller.Io.FixDigitalOutput",
                        "Controller.IO.HeatingElement",
                        "Controller.Heat.Heatingelement",
                        "Controller.IO.Heating.Room",
                        "Controller.Io.HeatPump.SgReady",
                    ]),
                ].flat(2),
            },
            {
                category: {
                    title: translate.instant("SETTINGS.CATEGORY.TITLE.TEMPERATURE_SENSORS"),
                    icon: "thermometer-outline",
                },
                factories: [
                    EdgeConfig.getFactoriesByNature(factories, "io.openems.edge.thermometer.api.Thermometer"),
                ].flat(2),
            },
            {
                category: {
                    title: translate.instant("SETTINGS.CATEGORY.TITLE.EXTERNAL_INTERFACES"),
                    icon: "megaphone-outline",
                },
                factories: [
                    EdgeConfig.getFactoriesByIds(factories, [
                        "Controller.Api.Websocket",
                        "Controller.Api.ModbusTcp",
                        "Controller.Api.ModbusTcp.ReadOnly",
                        "Controller.Api.ModbusTcp.ReadWrite",
                        "Controller.Api.ModbusRtu.ReadOnly",
                        "Controller.Api.ModbusRtu.ReadWrite",
                        "Controller.Api.MQTT",
                        "Controller.Api.Rest.ReadOnly",
                        "Controller.Api.Rest.ReadWrite",
                    ]),
                ].flat(2),
            },
            {
                category: {
                    title: translate.instant("SETTINGS.CATEGORY.TITLE.CLOUD_INTERFACES"),
                    icon: "cloud-outline",
                },
                factories: [
                    EdgeConfig.getFactoriesByIdsPattern(factories, [/TimeOfUseTariff\.*/]),
                    EdgeConfig.getFactoriesByIds(factories, ["Controller.Api.Backend", "Controller.Clever-PV"]),
                ].flat(2),
            },
            {
                category: {
                    title: translate.instant("SETTINGS.CATEGORY.TITLE.DEVICE_INTERFACES"),
                    icon: "swap-horizontal-outline",
                },
                factories: [
                    EdgeConfig.getFactoriesByIds(factories, [
                        "Bridge.Mbus",
                        "Bridge.Onewire",
                        "Bridge.Modbus.Serial",
                        "Bridge.Modbus.Tcp",
                        "Kaco.BlueplanetHybrid10.Core",
                    ]),
                ].flat(2),
            },
            {
                category: {
                    title: translate.instant("SETTINGS.CATEGORY.TITLE.STANDARD_COMPONENTS"),
                    icon: "resize-outline",
                },
                factories: [
                    EdgeConfig.getFactoriesByIds(factories, ["Controller.Debug.Log", "Controller.Debug.DetailedLog"]),
                    EdgeConfig.getFactoriesByNature(factories, "io.openems.edge.timedata.api.Timedata"),
                    EdgeConfig.getFactoriesByNature(factories, "io.openems.edge.predictor.api.oneday.Predictor24Hours"),
                    EdgeConfig.getFactoriesByNature(factories, "io.openems.edge.scheduler.api.Scheduler"),
                ].flat(2),
            },
            {
                category: {
                    title: translate.instant("SETTINGS.CATEGORY.TITLE.DEDICATED_CONTROLLERS"),
                    icon: "repeat-outline",
                },
                factories: [
                    EdgeConfig.getFactoriesByNature(factories, "io.openems.edge.controller.api.Controller"),
                ].flat(2),
            },
            {
                category: {
                    title: translate.instant("SETTINGS.CATEGORY.TITLE.OTHERS"),
                    icon: "radio-button-off-outline",
                },
                factories: Object.values(factories),
            },
        ];

        const ignoreFactoryIds: string[] = [];
        const result: CategorizedFactories[] = [];
        allFactories.forEach((item) => {
            const factories = item.factories
                // remove Factories from list that have already been listed before
                .filter((factory) => !ignoreFactoryIds.includes(factory.id))
                // remove duplicates
                .filter((e, i, arr) => arr.indexOf(e) === i);
            if (factories.length > 0) {
                factories.forEach((factory) => {
                    ignoreFactoryIds.push(factory.id);
                });
                result.push({ category: item.category, factories: factories.sort((a, b) => a.id.localeCompare(b.id)) });
            }
        });
        return result;
    }

    /**
     * Get Factories of Nature.
     *
     * @param factories The given EdgeConfig.Factory
     * @param includeNature The name of the Nature to be included
     * @param excludeNature An optional name of a Nature to be excluded
     */
    public static getFactoriesByNature(
        factories: { [id: string]: EdgeConfig.Factory },
        includeNature: string,
        excludeNature?: string,
    ): EdgeConfig.Factory[] {
        const result = [];
        const natures = EdgeConfig.getNaturesOfFactories(factories);
        const include = natures[includeNature];
        const excludes = excludeNature != null && excludeNature in natures ? natures[excludeNature].factoryIds : [];
        if (include) {
            for (const factoryId of include.factoryIds) {
                if (excludes.includes(factoryId)) {
                    continue;
                }
                if (factoryId in factories) {
                    result.push(factories[factoryId]);
                }
            }
        }
        return result;
    }

    public static getFactoriesByIds(
        factories: { [id: string]: EdgeConfig.Factory },
        factoryIds: string[],
    ): EdgeConfig.Factory[] {
        const result = [];
        for (const factoryId of factoryIds) {
            if (factoryId in factories) {
                result.push(factories[factoryId]);
            }
        }
        return result;
    }

    public static getFactoriesByIdsPattern(
        factories: { [id: string]: EdgeConfig.Factory },
        patterns: RegExp[],
    ): EdgeConfig.Factory[] {
        const result = [];
        for (const pattern of patterns) {
            for (const factoryId in factories) {
                if (pattern.test(factoryId)) {
                    result.push(factories[factoryId]);
                }
            }
        }
        return result;
    }

    public static getNaturesOfFactories(factories: { [id: string]: EdgeConfig.Factory }): {
        [natureId: string]: EdgeConfig.Nature;
    } {
        const natures: { [natureId: string]: EdgeConfig.Nature } = {};
        // initialize Factorys
        for (const [factoryId, factory] of Object.entries(factories)) {
            // Fill 'natures' map
            for (const natureId of factory.natureIds) {
                if (!(natureId in natures)) {
                    const parts = natureId.split(".");
                    const name = parts[parts.length - 1];
                    natures[natureId] = {
                        id: natureId,
                        name: name,
                        factoryIds: [],
                    };
                }
                natures[natureId].factoryIds.push(factoryId);
            }
        }
        return natures;
    }

    public isValid(): boolean {
        return Object.keys(this.components).length > 0 && Object.keys(this.factories).length > 0;
    }

    /**
     * Get Component-IDs of Component instances by the given Factory.
     *
     * @param factoryId The Factory PID.
     */
    public getComponentIdsByFactory(factoryId: string): string[] {
        const factory = this.factories[factoryId];
        if (factory) {
            return factory.componentIds;
        }
        return [];
    }

    /**
     * Gets the first component of components filtered by factory id.
     *
     * @param factoryId The factory id
     * @returns The first element with this factory id, if none found null
     */
    public getFirstComponentByFactoryId(factoryId: string): EdgeConfig.Component | null {
        const result = this.getComponentsByFactory(factoryId);

        if (result.length >= 1) {
            return result[0];
        }
        return null;
    }

    /**
     * Gets enabled Component instances by the given Factory.
     *
     * @param factoryId The Factory PID.
     */
    public getEnabledComponentsByFactory(factoryId: string): EdgeConfig.Component[] {
        return this.getComponentsByFactory(factoryId).filter((component) => component.isEnabled === true);
    }

    /**
     * Gets the first enabled component filtered by factory id.
     *
     * @param factoryId The factory id
     * @returns The first enabled component with this factory id, or null if none is found
     */
    public getFirstEnabledComponentByFactory(factoryId: string): EdgeConfig.Component | null {
        return this.getEnabledComponentsByFactory(factoryId)[0] ?? null;
    }

    public getFactoriesByNature(natureId: string): EdgeConfig.Factory[] {
        return EdgeConfig.getFactoriesByNature(this.factories, natureId);
    }

    /**
     * Get Factories by Factory-IDs.
     *
     * @param ids The given Factory-IDs.
     */
    public getFactoriesByIds(factoryIds: string[]): EdgeConfig.Factory[] {
        return EdgeConfig.getFactoriesByIds(this.factories, factoryIds);
    }

    /**
     * Get Factories by Factory-IDs pattern.
     *
     * @param ids The given Factory-IDs pattern.
     */
    public getFactoriesByIdsPattern(patterns: RegExp[]): EdgeConfig.Factory[] {
        return EdgeConfig.getFactoriesByIdsPattern(this.factories, patterns);
    }

    /**
     * Get Component instances by the given Factory.
     *
     * @param factoryId The Factory PID.
     */
    public getComponentsByFactory(factoryId: string): EdgeConfig.Component[] {
        const componentIds = this.getComponentIdsByFactory(factoryId);
        const result: EdgeConfig.Component[] = [];
        for (const componentId of componentIds) {
            result.push(this.components[componentId]);
        }
        return result;
    }

    /**
     * Get Component instances by the given Factory.
     *
     * @param factoryId The Factory PID.
     */
    public getComponentsByFactories(...factoryIds: TEnumKeys<typeof WidgetFactory>[]): EdgeConfig.Component[] {
        const components: EdgeConfig.Component[] = [];
        for (const factoryId of factoryIds) {
            components.push(...this.getComponentsByFactory(factoryId));
        }
        return components;
    }

    /**
     * Gets the Component Ids by the given Factories.
     *
     * @param factoryIds The Factory PIDs.
     * @returns The component Ids
     */
    public getComponentIdsByFactories(...factoryIds: string[]): string[] {
        const componentIds: string[] = [];

        for (const factory of factoryIds) {
            componentIds.push(...this.getComponentIdsByFactory(factory));
        }
        return componentIds;
    }

    /**
     * Get Component-IDs of Components that implement the given Nature.
     *
     * @param nature The given Nature.
     */
    public getComponentIdsImplementingNature(natureId: string): string[] {
        const result: string[] = [];
        const nature = this.natures[natureId];
        if (nature) {
            for (const factoryId of nature.factoryIds) {
                result.push(...this.getComponentIdsByFactory(factoryId));
            }
        }

        // Backwards compatibilty
        // TODO drop after full migration to ElectricityMeter
        switch (natureId) {
            // ElectricityMeter replaces SymmetricMeter (and AsymmetricMeter implicitely)
            case "io.openems.edge.meter.api.ElectricityMeter":
                result.push(...this.getComponentIdsImplementingNature("io.openems.edge.meter.api.SymmetricMeter"));
        }

        return result;
    }

    /**
     * Get Components that implement the given Nature.
     *
     * @param nature The given Nature.
     */
    public getComponentsImplementingNature(natureId: string): EdgeConfig.Component[] {
        const result: EdgeConfig.Component[] = [];
        const nature = this.natures[natureId];
        if (nature) {
            for (const factoryId of nature.factoryIds) {
                result.push(...this.getComponentsByFactory(factoryId));
            }
        }

        // Backwards compatibilty
        // TODO drop after full migration to ElectricityMeter
        switch (natureId) {
            // ElectricityMeter replaces SymmetricMeter (and AsymmetricMeter implicitely)
            case "io.openems.edge.meter.api.ElectricityMeter":
                result.push(...this.getComponentsImplementingNature("io.openems.edge.meter.api.SymmetricMeter"));
        }

        ArrayUtils.sortAlphabetically(result, (component) => component.alias);
        return result;
    }

    /**
     * Get enabled Components that implement the given Nature.
     *
     * @param natureId The given Nature.
     */
    public getEnabledComponentsImplementingNature(natureId: string): EdgeConfig.Component[] {
        return this.getComponentsImplementingNature(natureId).filter((component) => component.isEnabled === true);
    }

    /**
     * Get the implemented NatureIds by Factory-ID.
     *
     * @param factoryId The Factory-ID
     */
    public getNatureIdsByFactoryId(factoryId: string): string[] {
        const factory = this.factories[factoryId];
        if (factory) {
            return factory.natureIds;
        }
        return [];
    }

    /**
     * Get a component by another components property
     *
     * @param otherComponentId The other component
     * @param property The property of the other component
     * @returns The component, if found, else null
     */
    public getComponentFromOtherComponentsProperty(
        otherComponentId: string,
        property: string,
    ): EdgeConfig.Component | null {
        const component = this.components[otherComponentId];
        if (component != null && ObjectUtils.hasKeys(component.properties, [property])) {
            const id = ObjectUtils.getValueByKeySafely(component.properties, property);
            if (id == null || !ObjectUtils.hasKeys(this.components, [id])) {
                return null;
            }
            return this.components[id];
        }
        return null;
    }

    /**
     * Determines if component has nature
     *
     * @param nature The given Nature.
     * @param componentId The Component-ID
     */
    public hasComponentNature(nature: EdgeConfig.NatureString, componentId: string) {
        const natureIds = this.getNatureIdsByComponentId(componentId);
        return natureIds.includes(nature);
    }

    /**
     * Determines if component has factory id
     *
     * @param nature The given Nature.
     * @param componentId The Component-ID
     */
    public hasComponentFactory(factoryId: string, component: EdgeConfig.Component) {
        return component.factoryId === factoryId;
    }

    /**
     * Determines if component has at least one of the given factory ids
     *
     * @param factoryIds The given factory ids.
     * @returns True, if at least one of the passed factory ids, exists in config
     */
    public hasFactories(factoryIds: string[]): boolean {
        return Object.entries(this.components).some(([id, component]) => factoryIds.includes(component.factoryId));
    }

    /** Determines if Edge has a Storage device */
    public hasStorage(): boolean {
        if (this.getComponentIdsImplementingNature("io.openems.edge.ess.api.SymmetricEss").length > 0) {
            return true;
        }
        return false;
    }

    /** Determines if Edge has a Meter device */
    public hasMeter(): boolean {
        if (this.getComponentIdsImplementingNature("io.openems.edge.meter.api.ElectricityMeter").length > 0) {
            return true;
        }
        return false;
    }

    /** Determines if Edge has a producing device */
    public hasProducer(): boolean {
        // Do we have a Ess DC Charger?
        if (this.getComponentsImplementingNature("io.openems.edge.ess.dccharger.api.EssDcCharger").length > 0) {
            return true;
        }
        // Do we have a Meter with type PRODUCTION?
        for (const component of this.getComponentsImplementingNature("io.openems.edge.meter.api.ElectricityMeter")) {
            if (component.isEnabled && this.isProducer(component)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Is the given Meter of type 'PRODUCTION'?
     *
     * @param component The Meter Component
     * @returns True for PRODUCTION
     */
    public isProducer(component: EdgeConfig.Component) {
        if (component.properties["type"] == "PRODUCTION") {
            return true;
        }
        const natureIds = this.getNatureIdsByFactoryId(component.factoryId);
        if (
            natureIds.includes("io.openems.edge.pvinverter.api.ManagedSymmetricPvInverter") ||
            natureIds.includes("io.openems.edge.ess.dccharger.api.EssDcCharger")
        ) {
            return true;
        }
        // TODO properties in OSGi Component annotations are not transmitted correctly with Apache Felix SCR
        switch (component.factoryId) {
            case "Fenecon.Dess.PvMeter":
            case "Fenecon.Mini.PvMeter":
            case "Fenecon.Pro.PvMeter":
            case "Simulator.ProductionMeter.Acting":
                return true;
        }
        return false;
    }

    /**
     * Is the given Meter of type 'CONSUMPTION_METERED'?
     *
     * @param component The Meter Component
     * @returns True for CONSUMPTION_METERED
     */
    public isTypeConsumptionMetered(component: EdgeConfig.Component) {
        if (component.properties["type"] == "CONSUMPTION_METERED") {
            return true;
        }

        switch (component.factoryId) {
            case "GoodWe.EmergencyPowerMeter":
            case "Controller.IO.Heating.Room":
                return true;
        }
        const natures = this.getNatureIdsByFactoryId(component.factoryId);
        if (
            natures.includes("io.openems.edge.evcs.api.Evcs") &&
            !natures.includes("io.openems.edge.evcs.api.MetaEvcs")
        ) {
            return true;
        }
        if (natures.includes("io.openems.edge.evse.api.chargepoint.EvseChargePoint")) {
            return true;
        }
        if (natures.includes("io.openems.edge.heat.api.Heat")) {
            return true;
        }
        return false;
    }

    /**
     * Is the given Meter of type 'GRID'?
     *
     * @param component The Meter Component
     * @returns True for GRID
     */
    public isTypeGrid(component: EdgeConfig.Component) {
        if (component.properties["type"] == "GRID") {
            return true;
        }

        switch (component.factoryId) {
            case "GoodWe.Grid-Meter":
            case "Kaco.BlueplanetHybrid10.GridMeter":
            case "Fenecon.Dess.GridMeter":
            case "Fenecon.Mini.GridMeter":
            case "Kostal.Piko.GridMeter":
            case "SolarEdge.Grid-Meter":
            case "Simulator.GridMeter.Acting":
            case "Simulator.GridMeter.Reacting":
                return true;
        }
        return false;
    }

    public listAvailableFactories(translate: TranslateService): CategorizedFactories[] {
        return EdgeConfig.listAvailableFactories(this.factories, translate);
    }

    /** Returns the corresponding icon for a given factory */
    public getFactoryIcon(factory: EdgeConfig.Factory, translate: TranslateService): string {
        // default icon, if no icons are found
        let result = "stats-chart-outline";
        this.listAvailableFactories(translate).forEach((availableFactories) => {
            availableFactories.factories.forEach((availableFactory) => {
                if (factory == availableFactory) {
                    result = availableFactories.category.icon;
                }
            });
        });
        return result;
    }

    /** Lists all active Components, grouped by category. */
    public listActiveComponents(
        ignoreComponentIds: string[] = [],
        translate: TranslateService,
    ): CategorizedComponents[] {
        const allComponents = [];
        const factories = this.listAvailableFactories(translate);
        for (const entry of factories) {
            const components: EdgeConfig.Component[] = [];
            for (const factory of entry.factories) {
                components.push(...this.getComponentsByFactory(factory.id));
            }
            allComponents.push({
                category: entry.category,
                components: components,
            });
        }
        const result: CategorizedComponents[] = [];
        allComponents.forEach((item: CategorizedComponents) => {
            const components = item.components
                // remove Components from list that have already been listed before
                .filter((component) => !ignoreComponentIds.includes(component.id))
                // remove duplicates
                .filter((e, i, arr) => arr.indexOf(e) === i);
            ArrayUtils.sortAlphabetically(components, (component) => component.alias);
            if (components.length > 0) {
                components.forEach((component) => {
                    ignoreComponentIds.push(component.id);
                });
                // item.category.title = translate.instant()
                result.push({ category: item.category, components: components });
            }
        });
        return result;
    }

    /**
     * Get the implemented Natures by Component-ID.
     *
     * @param componentId The Component-ID
     */
    public getNatureIdsByComponentId(componentId: string): string[] {
        const component = this.components[componentId];
        if (!component) {
            return [];
        }
        const factoryId = component.factoryId;
        return this.getNatureIdsByFactoryId(factoryId);
    }

    /**
     * Get the Component.
     *
     * @deprecated Use {@link getComponentSafely}, not entirely refactored cause too many files would have been touched
     * @param componentId The Component-ID
     */
    public getComponent(componentId: string): EdgeConfig.Component {
        return this.components[componentId];
    }
    /**
     * Gets the Component safely.
     *
     * @param componentId The Component-ID
     * @returns A component
     */
    public getComponentSafely(componentId: string | null): EdgeConfig.Component | null {
        if (componentId !== null && componentId in this.components) {
            return this.components[componentId];
        }
        return null;
    }

    /**
     * Gets the Component safely.
     *
     * @param componentId The Component-ID
     * @returns A component, or if not found, a dummy edge config component
     */
    public getComponentSafelyOrDefault(componentId: string): EdgeConfig.Component {
        return this.getComponentSafely(componentId) ?? new EdgeConfig.Component();
    }

    /**
     * Get the Component properties.
     *
     * @param componentId The Component-ID
     */
    public getComponentProperties(componentId: string): { [key: string]: any } {
        const component = this.components[componentId];
        if (component) {
            return component.properties;
        }
        return {};
    }

    /**
     * Get Channel.
     *
     * @param address The ChannelAddress
     */
    public getChannel(address: ChannelAddress): EdgeConfig.ComponentChannel | null {
        const component = this.components[address.componentId];
        if (component?.channels) {
            return component.channels[address.channelId];
        }
        return null;
    }

    /**
     * Safely gets a property from a component, if it exists, else returns null.
     *
     * @param component The component from which to retrieve the property.
     * @param property The property name to retrieve.
     * @returns The property value if it exists, otherwise null.
     */
    public getPropertyFromComponent<T>(component: EdgeConfig.Component | null, property: string): T | null {
        return component?.properties[property] ?? null;
    }

    /**
     * Safely gets a property from a component id, if it exists, else returns null.
     *
     * @param component The component id from the respective component.
     * @param property The property name to retrieve.
     * @returns The property value if it exists, otherwise null.
     */
    public getPropertyFromComponentId<T>(id: EdgeConfig.Component["id"], property: string): T | null {
        const component = this.getComponent(id);
        return component?.properties[property] ?? null;
    }

    /**
     * Merges the given Components into this config and recomputes derived state (factories, natures, widgets), without
     * allocating a new EdgeConfig instance.
     *
     * @param edge The edge, needed to re-parse widgets
     * @param components The Components to merge in, keyed by Component-ID
     */
    public updateComponents(edge: Edge, components: { [id: string]: EdgeConfig.Component }): void {
        this.mergeComponents(components);
        this.refresh(edge);
    }

    /** Merges parsed Components into {@link components} in place. */
    private mergeComponents(components: { [id: string]: EdgeConfig.Component }): void {
        for (const [id, source] of Object.entries(components)) {
            const component = EdgeConfig.Component.of(source);
            if (component == null) {
                continue;
            }
            this.components[id] = component;
        }
    }

    /** Recomputes Component defaults, the 'factories'/'natures' maps and Widgets from the current 'components'. */
    private refresh(edge: Edge): void {
        // initialize Components
        for (const componentId in this.components) {
            const component = this.components[componentId];
            component.id = componentId;
            if ("enabled" in component.properties) {
                component.isEnabled = component.hasPropertyValue("enabled", true);
            } else {
                component.isEnabled = true;
            }
        }

        // reset previously derived state so repeated calls don't accumulate stale entries
        for (const natureId in this.natures) {
            delete this.natures[natureId];
        }

        // initialize Factorys
        for (const factoryId in this.factories) {
            const factory = this.factories[factoryId];
            factory.id = factoryId;
            factory.componentIds = [];

            // Fill 'natures' map
            for (const natureId of factory.natureIds) {
                if (!(natureId in this.natures)) {
                    const parts = natureId.split(".");
                    const name = parts[parts.length - 1];
                    this.natures[natureId] = {
                        id: natureId,
                        name: name,
                        factoryIds: [],
                    };
                }
                this.natures[natureId].factoryIds.push(factoryId);
            }
        }

        if (Object.keys(this.components).length != 0 && Object.keys(this.factories).length == 0) {
            console.warn("Factory definitions are missing.");
        } else {
            for (const componentId in this.components) {
                const component = this.components[componentId];
                if (component.factoryId === "") {
                    continue; // Singleton components have no factory-PID
                }
                const factory = this.factories[component.factoryId];
                if (!factory) {
                    console.warn(
                        "Factory definition [" + component.factoryId + "] for [" + componentId + "] is missing.",
                    );
                    continue;
                }

                // Complete 'factories' map
                factory.componentIds.push(componentId);
            }

            for (const factory of Object.values(this.factories)) {
                ArrayUtils.sortAlphabetically(
                    factory.componentIds,
                    (componentId) => this.components[componentId].alias,
                );
            }
        }

        // Initialize Widgets
        this.widgets = Widgets.parseWidgets(edge, this);
    }
}

export class PlainEdgeConfig extends EdgeConfig {
    constructor(edge: Edge, config?: any) {
        super(edge, config);
    }
}

export enum PersistencePriority {
    VERY_LOW = "VERY_LOW", //
    LOW = "LOW", //
    MEDIUM = "MEDIUM", //
    HIGH = "HIGH", //
    VERY_HIGH = "VERY_HIGH", //
}

export namespace PersistencePriority {
    export const DEFAULT_CHANNEL_PRIORITY: string = PersistencePriority.VERY_LOW;
    export const DEFAULT_GLOBAL_PRIORITY: string = PersistencePriority.HIGH;

    /**
     * Checks if given prio1 is less than prio2
     *
     * @param prio1 The prio that will be compared
     * @param prio2 The prio to compare it to
     * @returns True if prio1 is less than prio2
     */
    export function isLessThan(prio1: string, prio2: string): boolean {
        if (typeof prio1 !== "string" || typeof prio2 !== "string") {
            return false;
        }
        return Object.keys(PersistencePriority).indexOf(prio1) < Object.keys(PersistencePriority).indexOf(prio2);
    }
}

export namespace EdgeConfig {
    export class ComponentChannel {
        public readonly type!: "BOOLEAN" | "SHORT" | "INTEGER" | "LONG" | "FLOAT" | "DOUBLE" | "STRING";
        public readonly accessMode!: "RO" | "RW" | "WO";
        public readonly unit!: string;
        public readonly category!: "OPENEMS_TYPE" | "ENUM" | "STATE";
        public readonly level!: "INFO" | "OK" | "WARNING" | "FAULT";
        public readonly persistencePriority?: PersistencePriority;
        public readonly text!: string;
        public readonly options?: { [key: string]: number };
    }

    export class Component {
        constructor(
            public id: string = "",
            public alias: string = "",
            public isEnabled: boolean = false,
            public showProperties: boolean = false,
            public readonly factoryId: string = "",
            public readonly properties: { [key: string]: any } = {},
            public readonly channels?: { [channelId: string]: ComponentChannel },
        ) {}

        public static of(component: EdgeConfig.Component | null): EdgeConfig.Component | null {
            if (component == null) {
                return null;
            }
            return new EdgeConfig.Component(
                component.id,
                component.alias,
                component.isEnabled,
                component.showProperties ?? false,
                component.factoryId,
                component.properties,
                component.channels ?? {},
            );
        }

        /* Safely gets a property from a component, if it exists, else returns null.
         *
         * @param component The component from which to retrieve the property.
         * @param property The property name to retrieve.
         * @returns The property value if it exists, otherwise null.
         */
        public getPropertyFromComponent<T>(property: string): T | null {
            return this.properties[property] ?? null;
        }

        /**
         * Checks if property has a given value
         *
         * @param propertyName - The name of the property to check.
         * @param value - The value to compare against.
         * @returns True if the property exists and has the given value; otherwise, false.
         */
        public hasPropertyValue<T>(propertyName: string, value: T): boolean {
            const propertyValue = this.getPropertyFromComponent<T>(propertyName);
            if (!propertyValue) {
                return false;
            }

            if (typeof value === "boolean" && typeof propertyValue === "string") {
                return propertyValue.toLowerCase() === String(value);
            }

            if (typeof value === "string" && typeof propertyValue === "boolean") {
                return String(propertyValue) === value.toLowerCase();
            }

            if (typeof value === "number" && typeof propertyValue === "string") {
                return Number(propertyValue) === value;
            }

            if (typeof value === "string" && typeof propertyValue === "number") {
                return propertyValue === Number(value);
            }

            return propertyValue === value;
        }
    }

    export class FactoryProperty {
        public readonly id!: string;
        public readonly name!: string;
        public readonly description!: string;
        public readonly type!: string;
        public readonly isRequired!: boolean;
        public readonly isPassword!: boolean;
        public readonly defaultValue!: any;
        public readonly schema!: {};
    }

    export class Factory {
        public id: string = "";
        public componentIds: string[] = [];

        constructor(
            public readonly name: string,
            public readonly description: string,
            public readonly natureIds: string[] = [],
            public readonly properties: FactoryProperty[] = [],
        ) {}

        /**
         * Gets the FactoryProperty definition for a Property-ID.
         *
         * @param propertyId The Property-ID
         */
        static getPropertyForId(factory: Factory, propertyId: string): FactoryProperty | null {
            for (const property of factory.properties) {
                if (property.id === propertyId) {
                    return property;
                }
            }
            return null;
        }
    }

    export class Nature {
        public id: string = "";
        public name: string = "";
        public factoryIds: string[] = [];
    }

    /** Enforces nature ids with at least 3 dots */
    export type NatureString = `${string}.${string}.${string}.${string}${string}`;
}
