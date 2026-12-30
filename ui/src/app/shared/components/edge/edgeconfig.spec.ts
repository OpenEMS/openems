import { Type } from "@angular/core";
import { TranslateService } from "@ngx-translate/core";
import { TimeUnit } from "chart.js";
import { SumState } from "src/app/index/shared/sumState";
import { ChartConstants } from "src/app/shared/components/chart/chart.constants";

import { Role } from "../../type/role";
import { TEnumKeys } from "../../type/utility";
import { WidgetFactory } from "../../type/widget";
import { ButtonLabel } from "../modal/modal-button/modal-button";
import { TextIndentation } from "../modal/modal-line/modal-line";
import { OeImageComponent } from "../oe-img/oe-img";
import { OeFormlyField } from "../shared/oe-formly-component";
import { OeChartTester, OeFormlyViewTester } from "../shared/testing/tester";
import { Edge } from "./edge";
import { EdgeConfig, PersistencePriority } from "./edgeconfig";

describe("EdgeConfig component ordering", () => {
    const translate = { instant: (key: string) => key } as TranslateService;

    it("sorts components returned by a factory by alias", () => {
        const config = DummyConfig.from(
            DummyConfig.Component.SOCOMEC_CONSUMPTION_METER("meter0", "Meter 10"),
            DummyConfig.Component.SOCOMEC_CONSUMPTION_METER("meter1", ""),
            DummyConfig.Component.SOCOMEC_CONSUMPTION_METER("meter2", "Meter 2"),
        );

        expect(config.getComponentsByFactory("Meter.Socomec.Threephase").map((component) => component.alias)).toEqual([
            "Meter 2",
            "Meter 10",
            "",
        ]);
    });

    it("sorts components across factories when listed by nature", () => {
        const nullAlias = DummyConfig.Component.GOODWE_GRID_METER("goodwe1", "Meter 1");
        nullAlias.alias = null as unknown as string;
        const config = DummyConfig.from(
            DummyConfig.Component.GOODWE_GRID_METER("goodwe0", "Meter 10"),
            nullAlias,
            DummyConfig.Component.SOCOMEC_CONSUMPTION_METER("meter0", "Meter 2"),
            DummyConfig.Component.SOCOMEC_CONSUMPTION_METER("meter1", ""),
        );

        const aliases = config
            .getComponentsImplementingNature("io.openems.edge.meter.api.ElectricityMeter")
            .map((component) => component.alias);
        expect(aliases.slice(0, 2)).toEqual(["Meter 2", "Meter 10"]);
        expect(aliases.slice(2)).toEqual(jasmine.arrayWithExactContents(["", null]));
    });

    it("sorts active components by alias instead of component ID", () => {
        const nullAlias = DummyConfig.Component.GOODWE_GRID_METER("goodwe1", "Meter 1");
        nullAlias.alias = null as unknown as string;
        const config = DummyConfig.from(
            DummyConfig.Component.GOODWE_GRID_METER("goodwe0", "Meter 10"),
            nullAlias,
            DummyConfig.Component.SOCOMEC_CONSUMPTION_METER("meter0", "Meter 2"),
            DummyConfig.Component.SOCOMEC_CONSUMPTION_METER("meter1", ""),
        );

        const meterCategory = config
            .listActiveComponents([], translate)
            .find((category) => category.components.length > 0);
        const aliases = meterCategory?.components.map((component) => component.alias);
        expect(aliases?.slice(0, 2)).toEqual(["Meter 2", "Meter 10"]);
        expect(aliases?.slice(2)).toEqual(jasmine.arrayWithExactContents(["", null]));
    });
});

export namespace DummyConfig {
    export function dummyEdge(values: {
        edgeId?: string;
        comment?: string;
        producttype?: string;
        version?: string;
        role?: Role;
        isOnline?: boolean;
        lastmessage?: Date;
        sumState?: SumState;
        firstSetupProtocol?: Date;
        settings?: Edge["settings"];
    }): Edge {
        return new Edge(
            values.edgeId ?? "edge0",
            values.comment ?? "edge0",
            values.producttype ?? "",
            values.version ?? "2023.3.5",
            values.role ?? Role.ADMIN,
            values.isOnline ?? true,
            values.lastmessage ?? new Date(),
            values.sumState ?? SumState.OK,
            values.firstSetupProtocol ?? new Date(0),
            // Preserve absent settings despite the constructor's non-nullable type.
            values.settings ?? null!,
        );
    }

    const DUMMY_EDGE: Edge = new Edge(
        "edge0",
        "",
        "",
        "2023.3.5",
        Role.ADMIN,
        true,
        new Date(),
        SumState.OK,
        new Date(0),
        // Preserve the shared fixture without settings.
        null!,
    );
    export function from(...components: Component[]): EdgeConfig {
        return new EdgeConfig(DUMMY_EDGE, <EdgeConfig>{
            components: <unknown>components?.reduce((acc, c) => {
                c.factoryId = c.factory.id;
                return { ...acc, [c.id]: c };
            }, {}),
            factories: components?.reduce<EdgeConfig["factories"]>((p, c) => {
                p[c.factory.id] = new EdgeConfig.Factory(c.factory.id, "", c.factory.natureIds);
                return p;
            }, {}),
        });
    }

    export function convertDummyEdgeConfigToRealEdgeConfig(edgeConfig: EdgeConfig): EdgeConfig {
        const components = Object.values(edgeConfig?.components) ?? null;

        const factories: Record<
            string,
            {
                componentIds: string[];
                description: string;
                id: string;
                name: string;
                natureIds: string[];
                properties: EdgeConfig.Factory["properties"];
            }
        > = {};
        components.forEach((obj) => {
            if (factories[obj.factoryId]) {
                factories[obj.factoryId].componentIds = [...factories[obj.factoryId].componentIds, obj.id];
            } else {
                factories[obj.factoryId] = {
                    componentIds: [obj.id],
                    description: "",
                    id: obj.factoryId,
                    name: obj.factoryId,
                    natureIds: edgeConfig.factories[obj.factoryId].natureIds,
                    properties: [],
                };
            }
        });

        return new EdgeConfig(DUMMY_EDGE, <EdgeConfig>{
            components: edgeConfig.components,
            factories: factories,
        });
    }

    export namespace Factory {
        export const META: Factory = {
            id: "Core.Meta",
            natureIds: [
                "io.openems.edge.common.jsonapi.ComponentJsonApi",
                "io.openems.edge.common.modbusslave.ModbusSlave",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.common.meta.Meta",
            ],
        };
        export const SUM: Factory = {
            id: "Core.Sum",
            natureIds: [
                "io.openems.edge.common.sum.Sum",
                "io.openems.edge.common.modbusslave.ModbusSlave",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.timedata.api.TimedataProvider",
            ],
        };

        export const METER_SOCOMEC_THREEPHASE: Factory = {
            id: "Meter.Socomec.Threephase",
            natureIds: [
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.bridge.modbus.api.ModbusComponent",
                "io.openems.edge.common.modbusslave.ModbusSlave",
                "io.openems.edge.meter.api.ElectricityMeter",
                "io.openems.edge.meter.socomec.SocomecMeter",
                "io.openems.edge.meter.socomec.threephase.SocomecMeterThreephase",
            ],
        };

        export const METER_GOODWE_GRID: Factory = {
            id: "GoodWe.Grid-Meter",
            natureIds: [
                "io.openems.edge.goodwe.gridmeter.GoodWeGridMeter",
                "io.openems.edge.meter.api.ElectricityMeter",
                "io.openems.edge.bridge.modbus.api.ModbusComponent",
                "io.openems.edge.common.modbusslave.ModbusSlave",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.timedata.api.TimedataProvider",
            ],
        };

        export const CHARGER_GOODWE_MPPT_TWO_STRING: Factory = {
            id: "GoodWe.Charger.Mppt.Two-String",
            natureIds: [
                "io.openems.edge.common.modbusslave.ModbusSlave",
                "io.openems.edge.ess.dccharger.api.EssDcCharger",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.goodwe.charger.GoodWeCharger",
                "io.openems.edge.timedata.api.TimedataProvider",
            ],
        };

        export const EVCS_KEBA_KECONTACT: Factory = {
            id: "Evcs.Keba.KeContact",
            natureIds: [
                "io.openems.edge.evcs.keba.kecontact.EvcsKebaKeContact",
                "io.openems.edge.common.modbusslave.ModbusSlave",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.evcs.api.ManagedEvcs",
                "io.openems.edge.evcs.api.Evcs",
            ],
        };

        export const EVSE_CHARGEPOINT_KEBA_UDP: Factory = {
            id: "Evse.ChargePoint.Keba.UDP",
            natureIds: [
                "io.openems.edge.meter.api.ElectricityMeter",
                "io.openems.edge.evse.chargepoint.keba.common.KebaUdp",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.evse.api.chargepoint.EvseChargePoint",
                "io.openems.edge.evse.chargepoint.keba.common.EvseKeba",
                "io.openems.edge.timedata.api.TimedataProvider",
            ],
        };

        export const EVSE_CHARGEPOINT_ALFEN: Factory = {
            id: "Evse.ChargePoint.Alfen",
            natureIds: [
                "io.openems.edge.meter.api.ElectricityMeter",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.evse.api.chargepoint.EvseChargePoint",
                "io.openems.edge.evse.chargepoint.alfen.EvseAlfen",
                "io.openems.edge.timedata.api.TimedataProvider",
                "io.openems.edge.bridge.modbus.api.ModbusComponent",
            ],
        };

        export const ESS_GENERIC_MANAGEDSYMMETRIC: Factory = {
            id: "Ess.Generic.ManagedSymmetric",
            natureIds: [
                "io.openems.edge.goodwe.common.GoodWe",
                "io.openems.edge.bridge.modbus.api.ModbusComponent",
                "io.openems.edge.common.modbusslave.ModbusSlave",
                "io.openems.edge.ess.api.SymmetricEss",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.ess.api.HybridEss",
                "io.openems.edge.goodwe.ess.GoodWeEss",
                "io.openems.edge.ess.api.ManagedSymmetricEss",
                "io.openems.edge.timedata.api.TimedataProvider",
            ],
        };
        export const EDGE_2_EDGE_WEBSOCKET_ESS: Factory = {
            id: "Edge2Edge.Websocket.Ess",
            natureIds: [
                "io.openems.edge.edge2edge.websocket.Edge2EdgeWebsocket",
                "io.openems.edge.ess.api.SymmetricEss",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.ess.api.ManagedSymmetricEss",
                "io.openems.edge.ess.api.AsymmetricEss",
                "io.openems.edge.edge2edge.websocket.ess.Edge2EdgeEss",
            ],
        };

        export const ESS_LIMITER_14A: Factory = {
            id: "Controller.Ess.Limiter14a",
            natureIds: [
                "io.openems.edge.controller.ess.limiter14a",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.timedata.api.TimedataProvider",
            ],
        };

        export const ESS_RCR: Factory = {
            id: "Controller.Ess.RippleControlReceiver",
            natureIds: [
                "io.openems.edge.common.meta.Meta",
                "io.openems.edge.controller.api.Controller",
                "io.openems.edge.controller.ess.ripplecontrolreceiver",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.timedata.api.TimedataProvider",
            ],
        };

        export const SOLAR_EDGE_PV_INVERTER: Factory = {
            id: "SolarEdge.PV-Inverter",
            natureIds: [
                "io.openems.edge.pvinverter.sunspec.SunSpecPvInverter",
                "io.openems.edge.meter.api.AsymmetricMeter",
                "io.openems.edge.meter.api.SymmetricMeter",
                "io.openems.edge.bridge.modbus.api.ModbusComponent",
                "io.openems.edge.common.modbusslave.ModbusSlave",
                "io.openems.edge.pvinverter.api.ManagedSymmetricPvInverter",
                "io.openems.edge.common.component.OpenemsComponent",
            ],
        };
        export const EVCS_HARDY_BARTH: Factory = {
            id: "Evcs.HardyBarth",
            natureIds: [
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.evcs.hardybarth.EvcsHardyBarth",
                "io.openems.edge.evcs.api.ManagedEvcs",
                "io.openems.edge.evcs.api.Evcs",
                "io.openems.edge.evcs.api.DeprecatedEvcs",
                "io.openems.edge.meter.api.ElectricityMeter",
            ],
        };

        export const EVCS_MENNEKES: Factory = {
            id: "Evcs.Mennekes",
            natureIds: [
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.evcs.hardybarth.EvcsHardyBarth",
                "io.openems.edge.evcs.api.ManagedEvcs",
                "io.openems.edge.evcs.api.Evcs",
                "io.openems.edge.meter.api.ElectricityMeter",
            ],
        };

        export const MODBUS_TCP_READWRITE: Factory = {
            id: "Controller.Api.ModbusTcp.ReadWrite",
            natureIds: [
                "io.openems.edge.common.jsonapi.JsonApi",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.controller.api.modbus.ModbusTcpApi",
                "io.openems.edge.controller.api.modbus.readwrite.ControllerApiModbusTcpReadWrite",
                "io.openems.edge.controller.api.Controller",
                "io.openems.edge.timedata.api.TimedataProvider",
            ],
        };

        export const MODBUS_RTU_READWRITE: Factory = {
            id: "Controller.Api.ModbusRtu.ReadWrite",
            natureIds: [
                "io.openems.edge.common.jsonapi.JsonApi",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.controller.api.modbus.ModbusRtuApi",
                "io.openems.edge.controller.api.modbus.readwrite.ControllerApiModbusRtuReadWrite",
                "io.openems.edge.controller.api.Controller",
                "io.openems.edge.timedata.api.TimedataProvider",
            ],
        };

        export const HEAT_PUMP_SG_READY: Factory = {
            id: "Controller.Io.HeatPump.SgReady",
            natureIds: [
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.controller.io.heatpump.sgready.ControllerIoHeatPumpSgReady",
                "io.openems.edge.controller.api.Controller",
                "io.openems.edge.timedata.api.TimedataProvider",
            ],
        };

        export const CONTROLLER_IO_HEATINGELEMENT: Factory = {
            id: "Controller.IO.HeatingElement",
            natureIds: [
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.controller.io.heatingelement.ControllerIoHeatingElement",
                "io.openems.edge.controller.api.Controller",
                "io.openems.edge.timedata.api.TimedataProvider",
            ],
        };

        export const GOODWE_CHARGER_PV_1: Factory = {
            id: "GoodWe.Charger-PV1",
            natureIds: [
                "io.openems.edge.bridge.modbus.api.ModbusComponent",
                "io.openems.edge.ess.dccharger.api.EssDcCharger",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.goodwe.charger.GoodWeCharger",
                "io.openems.edge.timedata.api.TimedataProvider",
            ],
        };

        export const CONTROLLER_ESS_EMERGENCY_CAPACITY_RESERVE: Factory = {
            id: "Controller.Ess.EmergencyCapacityReserve",
            natureIds: [
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.controller.ess.emergencycapacityreserve.ControllerEssEmergencyCapacityReserve",
                "io.openems.edge.controller.api.Controller",
            ],
        };
        export const Heat_MYPV_ACTHOR: Factory = {
            id: "Heat.MyPv",
            natureIds: [
                "io.openems.edge.heat.mypv.HeatMyPv",
                "io.openems.edge.energy.api.EnergySchedulable",
                "io.openems.edge.meter.api.ElectricityMeter",
                "io.openems.edge.common.jsonapi.ComponentJsonApi",
                "io.openems.edge.heat.api.ManagedHeatElement",
                "io.openems.edge.bridge.modbus.api.ModbusComponent",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.timedata.api.TimedataProvider",
                "io.openems.edge.controller.api.Controller",
                "io.openems.edge.heat.api.Heat",
            ],
        };

        export const CONTROLLER_CLEVER_PV: Factory = {
            id: "Controller.Clever-PV",
            natureIds: [
                "io.openems.edge.controller.cleverpv.ControllerCleverPv",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.timedata.api.TimedataProvider",
                "io.openems.edge.controller.api.Controller",
            ],
        };

        export const CONTROLLER_IO_FIX_DIGITAL_OUTPUT: Factory = {
            id: "Controller.Io.FixDigitalOutput",
            natureIds: [
                "io.openems.edge.controller.io.fixdigitaloutput.ControllerIoFixDigitalOutput",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.controller.api.Controller",
                "io.openems.edge.timedata.api.TimedataProvider",
            ],
        };

        export const EVSE_CONTROLLER_SINGLE: Factory = {
            id: "Evse.Controller.Single",
            natureIds: [
                "io.openems.edge.common.jsonapi.ComponentJsonApi",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.controller.api.Controller",
                "io.openems.edge.controller.evse.single.ControllerEvseSingle",
            ],
        };

        export const EVSE_ELECTRIC_VEHICLE_GENERIC: Factory = {
            id: "Evse.ElectricVehicle.Generic",
            natureIds: [
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.evse.electricvehicle.generic.EvseElectricVehicleGeneric",
                "io.openems.edge.evse.api.electricvehicle.EvseElectricVehicle",
            ],
        };

        export const SCHEDULER_JS_CALENDAR: Factory = {
            id: "Scheduler.JSCalendar",
            natureIds: [
                "io.openems.edge.scheduler.jscalendar.SchedulerJSCalendar",
                "io.openems.edge.common.jsonapi.ComponentJsonApi",
                "io.openems.edge.scheduler.api.Scheduler",
                "io.openems.edge.common.component.OpenemsComponent",
            ],
        };

        export const CONTROLLER_ESS_TIME_OF_USE_TARIFF: Factory = {
            id: "Controller.Ess.Time-Of-Use-Tariff",
            natureIds: [
                "io.openems.edge.energy.api.EnergySchedulable",
                "io.openems.edge.common.jsonapi.ComponentJsonApi",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.controller.ess.timeofusetariff.TimeOfUseTariffController",
                "io.openems.edge.controller.api.Controller",
                "io.openems.edge.timedata.api.TimedataProvider",
            ],
        };

        export const CONTROLLER_SYMMETRIC_FIXREACTIVEPOWER: Factory = {
            id: "Controller.Symmetric.FixReactivePower",
            natureIds: [
                "io.openems.edge.controller.symmetric.fixreactivepower.ControllerEssFixReactivePower",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.controller.api.Controller",
            ],
        };

        export const CONTROLLER_SYMMETRIC_PEAKSHAVING: Factory = {
            id: "Controller.Symmetric.PeakShaving",
            natureIds: [
                "io.openems.edge.controller.symmetric.peakshaving.ControllerEssPeakShaving",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.controller.api.Controller",
            ],
        };

        export const CONTROLLER_ASYMMETRIC_PEAKSHAVING: Factory = {
            id: "Controller.Asymmetric.PeakShaving",
            natureIds: [
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.controller.asymmetric.peakshaving.ControllerAsymmetricPeakShaving",
                "io.openems.edge.controller.api.Controller",
            ],
        };

        export const CONTROLLER_TIMESLOT_PEAKSHAVING: Factory = {
            id: "Controller.TimeslotPeakshaving",
            natureIds: [
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.controller.timeslot.peakshaving.ControllerTimeslotPeakShaving",
                "io.openems.edge.controller.api.Controller",
            ],
        };

        export const CONTROLLER_BRAIINS_SINGLE: Factory = {
            id: "Controller.BraiinsOS.Single",
            natureIds: [
                "io.openems.edge.energy.api.EnergySchedulable",
                "io.openems.edge.meter.api.ElectricityMeter",
                "io.openems.edge.common.jsonapi.ComponentJsonApi",
                "io.openems.edge.braiinsos.ControllerBraiinsSingle",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.controller.api.Controller",
                "io.openems.edge.timedata.api.TimedataProvider",
            ],
        };

        export const CONTROLLER_IO_CHANNEL_SINGLE_THRESHOLD: Factory = {
            id: "Controller.IO.ChannelSingleThreshold",
            natureIds: [
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.controller.io.channelsinglethreshold.ControllerIoChannelSingleThreshold",
                "io.openems.edge.controller.api.Controller",
                "io.openems.edge.timedata.api.TimedataProvider",
            ],
        };

        export const CONTROLLER_ESS_FIXACTIVEPOWER: Factory = {
            id: "Controller.Ess.FixActivePower",
            natureIds: [
                "io.openems.edge.controller.ess.fixactivepower.ControllerEssFixActivePower",
                "io.openems.edge.energy.api.EnergySchedulable",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.controller.api.Controller",
                "io.openems.edge.timedata.api.TimedataProvider",
            ],
        };

        export const CONTROLLER_ESS_PREPARE_BATTERY_EXTENSION: Factory = {
            id: "Controller.Ess.PrepareBatteryExtension",
            natureIds: [
                "io.openems.edge.controller.ess.fixstateofcharge.ControllerEssPrepareBatteryExtensionImpl",
                "io.openems.edge.controller.ess.fixstateofcharge.api.FixStateOfCharge",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.controller.api.Controller",
            ],
        };

        export const CONTROLLER_ESS_GRIDOPTIMIZEDCHARGE: Factory = {
            id: "Controller.Ess.GridOptimizedCharge",
            natureIds: [
                "io.openems.edge.controller.ess.gridoptimizedcharge.ControllerEssGridOptimizedCharge",
                "io.openems.edge.common.component.ComponentManagerProvider",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.controller.api.Controller",
                "io.openems.edge.timedata.api.TimedataProvider",
            ],
        };

        export const ESS_CONTROLLER_SINGLE: Factory = {
            id: "Ess.Controller.Single",
            natureIds: [
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.controller.api.Controller",
            ],
        };

        export const METER_MICROCARE_SDM630: Factory = {
            id: "Meter.Microcare.SDM630",
            natureIds: [
                "io.openems.edge.meter.api.ElectricityMeter",
                "io.openems.edge.meter.eastron.sdm630.MeterEastronSdm630",
                "io.openems.edge.bridge.modbus.api.ModbusComponent",
                "io.openems.edge.common.modbusslave.ModbusSlave",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.timedata.api.TimedataProvider",
            ],
        };

        export const SYSTEM_FENECON_INDUSTRIAL_XL: Factory = {
            id: "System.Fenecon.Industrial.Xl",
            natureIds: [
                "io.openems.edge.common.jsonapi.ComponentJsonApi",
                "io.openems.edge.system.fenecon.industrial.xl.SystemFeneconIndustrialXl",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.common.startstop.StartStoppable",
                "io.openems.edge.system.fenecon.industrial.jsonrpc.ErrorAcknowledgeRpc",
            ],
        };

        export const SYSTEM_FENECON_INDUSTRIAL_L: Factory = {
            id: "System.Fenecon.Industrial.L",
            natureIds: [
                "io.openems.edge.common.jsonapi.ComponentJsonApi",
                "io.openems.edge.bridge.modbus.api.ModbusComponent",
                "io.openems.edge.system.fenecon.industrial.l.SystemFeneconIndustrialL",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.common.startstop.StartStoppable",
                "io.openems.edge.system.fenecon.industrial.jsonrpc.ErrorAcknowledgeRpc",
                "io.openems.edge.timedata.api.TimedataProvider",
            ],
        };

        export const SYSTEM_FENECON_INDUSTRIAL_M: Factory = {
            id: "System.Fenecon.Industrial.M",
            natureIds: [
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.common.startstop.StartStoppable",
                "io.openems.edge.system.fenecon.industrial.m.SystemFeneconIndustrialM",
            ],
        };

        export const SYSTEM_FENECON_INDUSTRIAL_S: Factory = {
            id: "System.Fenecon.Industrial.S",
            natureIds: [
                "io.openems.edge.common.jsonapi.ComponentJsonApi",
                "io.openems.edge.system.fenecon.industrial.s.SystemFeneconIndustrialS",
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.common.startstop.StartStoppable",
                "io.openems.edge.system.fenecon.industrial.jsonrpc.ErrorAcknowledgeRpc",
            ],
        };

        export const CONTROLLER_CHP_SOC: Factory = {
            id: "Controller.CHP.SoC",
            natureIds: [
                "io.openems.edge.common.component.OpenemsComponent",
                "io.openems.edge.controller.chp.soc.ControllerChpSoc",
                "io.openems.edge.controller.api.Controller",
                "io.openems.edge.timedata.api.TimedataProvider",
            ],
        };
    }

    /** Naming should be according to Factory id */
    export namespace Component {
        export const META = (id: string = "_meta", alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factoryId: "Core.Meta",
            factory: Factory.META,
            properties: {
                enabled: "true",
            },
            channels: {},
        });
        export const SUM = (id: string = "_sum", alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factoryId: "Core.Sum",
            factory: Factory.SUM,
            properties: {
                enabled: "true",
            },
            channels: {},
        });
        export const EVCS_HARDY_BARTH = (id: string, alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factoryId: "Evcs.HardyBarth",
            factory: Factory.EVCS_HARDY_BARTH,
            properties: {
                enabled: "true",
            },
            channels: {},
        });

        export const EVCS_MENNEKES = (id: string, alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factoryId: "Evcs.Mennekes",
            factory: Factory.EVCS_MENNEKES,
            properties: {
                enabled: "true",
            },
            channels: {},
        });

        export const SOCOMEC_GRID_METER = (id: string, alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factoryId: "Meter.Socomec.Threephase",
            factory: Factory.METER_SOCOMEC_THREEPHASE,
            properties: {
                invert: false,
                modbusUnitId: 5,
                type: "GRID",
            },
            channels: {},
        });

        export const SOCOMEC_CONSUMPTION_METER = (id: string, alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.METER_SOCOMEC_THREEPHASE,
            factoryId: Factory.METER_SOCOMEC_THREEPHASE.id,
            properties: {
                enabled: "true",
                invert: false,
                modbusUnitId: 5,
                type: "CONSUMPTION_METERED",
            },
            channels: {},
        });
        export const GOODWE_GRID_METER = (id: string, alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.METER_GOODWE_GRID,
            properties: {
                invert: false,
                modbusUnitId: 5,
                type: "PRODUCTION",
            },
            channels: {},
        });

        export const GOODWE_CHARGER_MPPT_TWO_STRING = (id: string, alias?: string): Component => ({
            id: id,
            alias: alias,
            factory: Factory.CHARGER_GOODWE_MPPT_TWO_STRING,
            properties: {
                alias: "MPPT 1",
                enabled: true,
                "essOrBatteryInverter.id": "batteryInverter0",
                mpptPort: "MPPT_1",
            },
            channels: {},
        });

        export const SOLAR_EDGE_PV_INVERTER = (id: string, alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factoryId: "SolarEdge.PV-Inverter",
            factory: Factory.SOLAR_EDGE_PV_INVERTER,
            properties: {
                invert: false,
                modbusUnitId: 5,
                type: "PRODUCTION",
            },
            channels: {},
        });

        export const ESS_GENERIC_MANAGEDSYMMETRIC = (id: string, alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factoryId: "Ess.Generic.ManagedSymmetric",
            factory: Factory.ESS_GENERIC_MANAGEDSYMMETRIC,
            properties: {
                invert: false,
                modbusUnitId: 5,
            },
            channels: {},
        });

        export const EDGE_2_EDGE_WEBSOCKET_ESS = (id: string, alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factoryId: Factory.EDGE_2_EDGE_WEBSOCKET_ESS.id,
            factory: Factory.EDGE_2_EDGE_WEBSOCKET_ESS,
            properties: {
                invert: false,
                modbusUnitId: 5,
            },
            channels: {},
        });

        export const ESS_LIMITER_14A = (id: string, alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.ESS_LIMITER_14A,
            properties: {
                enabled: "true",
                ["ess.id"]: "ess0",
            },
            channels: {},
        });

        export const ESS_RCR = (id: string, alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.ESS_RCR,
            properties: {
                enabled: "true",
                ["ess.id"]: "ess0",
            },
            channels: {},
        });

        export const ESS_CONTROLLER_SINGLE = (
            id: string = "ctrlEssSingle0",
            alias?: string,
            properties: { [property: string]: any } = {},
        ): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.ESS_CONTROLLER_SINGLE,
            factoryId: Factory.ESS_CONTROLLER_SINGLE.id,
            properties: {
                enabled: true,
                "ess.id": "ess0",
                ...properties,
            },
            isEnabled: properties["enabled"] ?? true,
            channels: {},
        });

        export const EVCS_KEBA_KECONTACT = (id: string, alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.EVCS_KEBA_KECONTACT,
            properties: {
                invert: false,
                modbusUnitId: 5,
                // TODO
                type: "CONSUMPTION_METERED",
            },
            channels: {},
        });

        export const EVSE_CHARGEPOINT_KEBA_UDP = (id: string, alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.EVSE_CHARGEPOINT_KEBA_UDP,
            properties: {
                alias: alias ?? id,
                enabled: true,
                readOnly: false,
            },
            channels: {},
        });

        export const EVSE_CHARGEPOINT_ALFEN = (id: string, alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.EVSE_CHARGEPOINT_ALFEN,
            properties: {
                alias: alias ?? id,
                enabled: true,
                readOnly: false,
            },
            channels: {},
        });

        export const GOODWE_CHARGER_PV_1 = (id: string, alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.GOODWE_CHARGER_PV_1,
            properties: {
                modbusUnitId: 5,
            },
            channels: {},
        });
        export const HEAT_MYPV_ACTHOR = (id: string, alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.Heat_MYPV_ACTHOR,
            properties: {
                enabled: "true",
                modbusUnitId: 1,
                readonly: true,
                // TODO
                type: "CONSUMPTION_METERED",
            },
            channels: {},
        });

        export const CONTROLLER_CLEVER_PV = (id: string, alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.CONTROLLER_CLEVER_PV,
            properties: {
                controlMode: "OFF",
                debugMode: "OFF",
                enabled: "true",
                readOnly: true,
                url: "xxx",
            },
            channels: {},
        });

        export const MODBUS_TCP_READWRITE = (id: string, alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.MODBUS_TCP_READWRITE,
            properties: {
                invert: false,
                modbusUnitId: 5,
                type: "PRODUCTION",
                writeChannels: [
                    "Ess0SetActivePowerEquals",
                    "Ess0SetActivePowerGreaterOrEquals",
                    "Ess0SetActivePowerLessOrEquals",
                    "Ess0SetReactivePowerEquals",
                    "Ess0SetReactivePowerGreaterOrEquals",
                    "Ess0SetReactivePowerLessOrEquals",
                ],
            },
            channels: {},
        });

        export const EMPPTY_MODBUS_TCP_READWRITE = (id: string, alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.MODBUS_TCP_READWRITE,
            properties: {
                invert: false,
                modbusUnitId: 5,
                type: "PRODUCTION",
                writeChannels: [],
            },
            channels: {},
        });

        export const CONTROLLER_ESS_EMERGENCY_CAPACITY_RESERVE = ({
            id = "ctrlEmergencyCapacityReserve0",
            essId = "ess0",
            isReserveSocEnabled = true,
            alias = id,
        }: {
            id?: string;
            essId?: string;
            isReserveSocEnabled?: boolean;
            alias?: string;
        }): Component => ({
            id: id,
            alias: alias ?? id,
            factoryId: "Controller.Ess.EmergencyCapacityReserve",
            factory: Factory.CONTROLLER_ESS_EMERGENCY_CAPACITY_RESERVE,
            isEnabled: true,
            properties: {
                modbusUnitId: 5,
                "ess.id": essId,
                isReserveSocEnabled: isReserveSocEnabled,
            },
            channels: {},
        });

        export const HEAT_PUMP_SG_READY = (id: string, alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.HEAT_PUMP_SG_READY,
            properties: {
                enabled: true,
                mode: "AUTOMATIC",
                "meter.id": "meter3",
            },
            channels: {},
        });

        export const CONTROLLER_IO_HEATINGELEMENT = (
            id: string = "ctrlIoHeatingElement0",
            alias?: string,
        ): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.CONTROLLER_IO_HEATINGELEMENT,
            properties: {},
            channels: {},
        });

        export const CONTROLLER_IO_FIX_DIGITAL_OUTPUT = (id: string, alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.CONTROLLER_IO_FIX_DIGITAL_OUTPUT,
            properties: {
                enabled: true,
                isOn: true,
                outputChannelAddress: "io0/Relay3",
            },
            channels: {},
        });

        export const EVSE_CONTROLLER_SINGLE = (
            id: string,
            properties: { alias: string; ["chargePoint.id"]: string; ["electricVehicle.id"]: string } = {
                "chargePoint.id": "evse0",
                "electricVehicle.id": "evseElectricVehicle0",
                alias: "",
            },
        ): Component => ({
            id: id,
            alias: properties.alias ?? id,
            factory: Factory.EVSE_CONTROLLER_SINGLE,
            properties: {
                ...properties,
                enabled: "true",
                jsCalendar: [],
                logVerbosity: "DEBUG_LOG",
                manualEnergySessionLimit: "0",
                mode: "MINIMUM",
                oneShot: "",
                phaseSwitching: "FORCE_THREE_PHASE",
            },
            channels: {},
        });

        export const EVSE_ELECTRIC_VEHICLE_GENERIC = (
            id: string = "evseElectricVehicle0",
            properties: { alias: string } = {
                alias: "evseElectricVehicle0",
            },
        ): Component => ({
            id: id,
            alias: properties.alias ?? id,
            factory: Factory.EVSE_ELECTRIC_VEHICLE_GENERIC,
            properties: {
                ...properties,
                canInterrupt: true,
                capacity: "50000",
                enabled: true,
                maxPowerSinglePhase: "7360",
                maxPowerThreePhase: "11040",
                minPowerSinglePhase: "1380",
                minPowerThreePhase: "4140",
            },
            channels: {},
        });

        export const SCHEDULER_JS_CALENDAR = (id: string = "scheduler0", alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.SCHEDULER_JS_CALENDAR,
            properties: {
                enabled: true,
                jsCalendar: [],
            },
            channels: {},
        });

        export const CONTROLLER_ESS_TIME_OF_USE_TARIFF = (
            id: string = "ctrlEssTimeOfUseTariff0",
            alias?: string,
        ): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.CONTROLLER_ESS_TIME_OF_USE_TARIFF,
            properties: {
                enabled: true,
                jsCalendar: [],
                logVerbosity: "DEBUG_LOG",
            },
            channels: {},
        });

        export const CONTROLLER_SYMMETRIC_FIXREACTIVEPOWER = (
            id: string = "ctrlFixReactivePower0",
            alias?: string,
        ): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.CONTROLLER_SYMMETRIC_FIXREACTIVEPOWER,
            properties: {
                enabled: true,
                jsCalendar: [],
                logVerbosity: "DEBUG_LOG",
            },
            channels: {},
        });

        export const CONTROLLER_SYMMETRIC_PEAKSHAVING = (
            id: string = "ctrlPeakShaving0",
            alias?: string,
        ): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.CONTROLLER_SYMMETRIC_PEAKSHAVING,
            properties: {},
            channels: {},
        });

        export const CONTROLLER_ASYMMETRIC_PEAKSHAVING = (
            id: string = "ctrlAsymmetricPeakShaving0",
            alias?: string,
        ): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.CONTROLLER_ASYMMETRIC_PEAKSHAVING,
            properties: {},
            channels: {},
        });

        export const CONTROLLER_TIMESLOT_PEAKSHAVING = (
            id: string = "ctrlTimeslotPeakShaving0",
            alias?: string,
        ): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.CONTROLLER_TIMESLOT_PEAKSHAVING,
            properties: {},
            channels: {},
        });

        export const CONTROLLER_BRAIINS_SINGLE = (id: string = "ctrlBraiinsSingle0", alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.CONTROLLER_BRAIINS_SINGLE,
            properties: {},
            channels: {},
        });

        export const CONTROLLER_IO_CHANNEL_SINGLE_THRESHOLD = (
            id: string = "ctrlIoChannelSingleThreshold0",
            alias?: string,
        ): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.CONTROLLER_IO_CHANNEL_SINGLE_THRESHOLD,
            properties: {},
            channels: {},
        });

        export const CONTROLLER_ESS_FIXACTIVEPOWER = (
            id: string = "ctrlEssFixActivePower0",
            alias?: string,
        ): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.CONTROLLER_ESS_FIXACTIVEPOWER,
            properties: {},
            channels: {},
        });

        export const CONTROLLER_ESS_PREPARE_BATTERY_EXTENSION = (
            id: string = "ctrlPrepareBatteryExtension0",
            alias?: string,
        ): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.CONTROLLER_ESS_PREPARE_BATTERY_EXTENSION,
            properties: {},
            channels: {},
        });

        export const CONTROLLER_ESS_GRIDOPTIMIZEDCHARGE = (
            id: string = "ctrlGridOptimizedCharge0",
            alias?: string,
        ): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.CONTROLLER_ESS_GRIDOPTIMIZEDCHARGE,
            properties: {},
            channels: {},
        });

        export const METER_MICROCARE_SDM630 = (id: string = "meter0", alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.METER_MICROCARE_SDM630,
            properties: {},
            channels: {},
        });

        export const SYSTEM_FENECON_INDUSTRIAL_XL = (id: string = "system0", alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.SYSTEM_FENECON_INDUSTRIAL_XL,
            properties: {},
            channels: {},
        });
        export const SYSTEM_FENECON_INDUSTRIAL_L = (id: string = "system0", alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.SYSTEM_FENECON_INDUSTRIAL_L,
            properties: {},
            channels: {},
        });
        export const SYSTEM_FENECON_INDUSTRIAL_M = (id: string = "system0", alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.SYSTEM_FENECON_INDUSTRIAL_M,
            properties: {},
            channels: {},
        });
        export const SYSTEM_FENECON_INDUSTRIAL_S = (id: string = "system0", alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.SYSTEM_FENECON_INDUSTRIAL_S,
            properties: {},
            channels: {},
        });

        export const CONTROLLER_CHP_SOC = (id: string = "ctrlChpSoc0", alias?: string): Component => ({
            id: id,
            alias: alias ?? id,
            factory: Factory.CONTROLLER_CHP_SOC,
            properties: {},
            channels: {},
        });
    }
}

/** Factories. */
// identifier `Factory` is also used in namespace

type Factory = {
    id: TEnumKeys<typeof WidgetFactory>;
    natureIds: string[];
};

/** Components */
// identifier `Component` is also used in namespace

export type Component = {
    id: string;
    alias: string | undefined; // defaults to id
    factory: Factory;
    factoryId?: string; // generated
    properties: { [property: string]: any };
    channels?: {};
    isEnabled?: boolean;
};

export const CHANNEL_LINE = (name: string, value: string, indentation?: TextIndentation): OeFormlyViewTester.Field => ({
    type: "channel-line",
    name: name,
    ...(indentation && { indentation: indentation }),
    value: value,
});

export const CHART_LINE = <T>(component: Type<T>, inputs?: Record<string, unknown>): OeFormlyViewTester.Field => ({
    type: "component-line",
    component: component.name,
    ...(inputs && { inputs }),
});

export const VALUE_FROM_CHANNELS_LINE = (
    name: string,
    value: string,
    indentation?: TextIndentation,
): OeFormlyViewTester.Field => ({
    type: "value-from-channels-line",
    name: name,
    ...(indentation && { indentation: indentation }),
    value: value,
});

export const PHASE_ADMIN = (
    name: string,
    voltage: string,
    current: string,
    power: string,
): OeFormlyViewTester.Field => ({
    type: "children-line",
    name: name,
    indentation: TextIndentation.SINGLE,
    children: [
        {
            type: "item",
            value: voltage,
        },
        {
            type: "item",
            value: current,
        },
        {
            type: "item",
            value: power,
        },
    ],
});

export const PHASE_GUEST = (name: string, power: string): OeFormlyViewTester.Field => ({
    type: "children-line",
    name: name,
    indentation: TextIndentation.SINGLE,
    children: [
        {
            type: "item",
            value: power,
        },
    ],
});

export const LINE_HORIZONTAL: OeFormlyViewTester.Field = {
    type: "horizontal-line",
};

export const LINE_INFO_PHASES_DE: OeFormlyViewTester.Field = {
    type: "info-line",
    name: "Die Summe der einzelnen Phasen kann aus technischen Gründen geringfügig von der Gesamtsumme abweichen.",
};

export const LINE_INFO = (text: string, style: string = ""): OeFormlyViewTester.Field => ({
    type: "info-line",
    name: text,
});
export const LINE_BUTTONS_FROM_FORM_CONTROL = (
    text: string,
    controlName: string,
    buttons: ButtonLabel[],
): OeFormlyViewTester.Field => ({
    type: "buttons-from-form-control-line",
    name: text,
    buttons: buttons,
    controlName: controlName,
});
export const RANGE_BUTTONS_FROM_FORM_CONTROL_LINE = <T>(
    controlName: string,
    expectedValue: T,
    properties: OeFormlyField.RangeLineProperties,
): OeFormlyViewTester.Field => ({
    type: "range-button-from-form-control-line",
    controlName,
    expectedValue,
    properties,
});
export const LINE_RADIO_BUTTONS_FROM_FORM_CONTROL = (
    text: string,
    controlName: string,
    buttons: ButtonLabel[],
): OeFormlyViewTester.Field => ({
    type: "radio-buttons-from-form-control-line",
    name: text,
    buttons: buttons,
    controlName: controlName,
});
export const SVG_LINE = (img: OeImageComponent["img"]): OeFormlyViewTester.Field => ({
    type: "image-line",
    img: img,
});
export const LINE_INPUT_FROM_FORM_CONTROL = (
    text: string,
    controlName: string,
    unit: string = "W",
    expectedValue: number | string | null = null,
): OeFormlyViewTester.Field => ({
    type: "input-line",
    name: text,
    controlName,
    properties: { unit },
    expectedValue,
});

export namespace ChartConfig {
    export const BAR_CHART_OPTIONS = (
        period: string,
        chartType: "line" | "bar",
        options: {
            [key: string]: {
                scale: { min: number; max: number };
                ticks: { stepSize: number };
            };
        },
        title?: string,
    ): OeChartTester.Dataset.Option => ({
        type: "option",
        options: {
            responsive: true,
            maintainAspectRatio: false,
            elements: {
                point: {
                    radius: 0,
                    hitRadius: 0,
                    hoverRadius: 0,
                },
                line: {
                    stepped: false,
                    fill: true,
                },
            },
            datasets: {
                bar: {
                    barPercentage: 1,
                },
                line: {},
            },
            plugins: {
                colors: {
                    enabled: false,
                },
                legend: {
                    display: true,
                    position: "bottom",
                    labels: {
                        color: "",
                    },
                },
                tooltip: {
                    intersect: false,
                    mode: "x",
                    callbacks: {},
                },
            },
            scales: {
                x: {
                    stacked: true,
                    offset: true,
                    type: "time",
                    ticks: {
                        source: "auto",
                        maxTicksLimit: 31,
                    },
                    bounds: "ticks",
                    adapters: {
                        date: {
                            locale: {
                                code: "de",
                                formatLong: {},
                                localize: {},
                                match: {},
                                options: {
                                    weekStartsOn: 1,
                                    firstWeekContainsDate: 4,
                                },
                            },
                        },
                    },
                    time: {
                        unit: period as TimeUnit,
                        displayFormats: {
                            datetime: "yyyy-MM-dd HH:mm:ss",
                            millisecond: "SSS [ms]",
                            second: "HH:mm:ss a",
                            minute: "HH:mm",
                            hour: "HH:00",
                            day: "dd",
                            week: "ll",
                            month: "MM",
                            quarter: "[Q]Q - YYYY",
                            year: "yyyy",
                        },
                    },
                },
                left: {
                    ...options["left"]?.scale,
                    ...(chartType === "line" ? { stacked: false } : {}),
                    title: {
                        text: "kWh",
                        display: false,
                        padding: 5,
                        font: { size: 11 },
                    },
                    beginAtZero: true,
                    position: "left",
                    grid: { display: true },
                    ticks: {
                        ...options["left"]?.ticks,
                        color: "",
                        padding: 5,
                        maxTicksLimit: ChartConstants.NUMBER_OF_Y_AXIS_TICKS,
                    },
                },
            },
        },
    });
    export const LINE_CHART_OPTIONS = (
        period: string,
        chartType: "line" | "bar",
        options: {
            [key: string]: {
                scale: { min: number; max: number };
                ticks: { stepSize: number };
            };
        },
        title?: string,
    ): OeChartTester.Dataset.Option => ({
        type: "option",
        options: {
            responsive: true,
            maintainAspectRatio: false,
            elements: {
                point: {
                    radius: 0,
                    hitRadius: 0,
                    hoverRadius: 0,
                },
                line: {
                    stepped: false,
                    fill: true,
                },
            },
            datasets: {
                bar: {},
                line: {},
            },
            plugins: {
                colors: {
                    enabled: false,
                },
                legend: {
                    display: true,
                    position: "bottom",
                    labels: {
                        color: "",
                    },
                },
                tooltip: {
                    intersect: false,
                    mode: "index",
                    callbacks: {},
                },
            },
            scales: {
                x: {
                    stacked: true,
                    offset: false,
                    type: "time",
                    ticks: {
                        source: "auto",
                        maxTicksLimit: 31,
                    },
                    bounds: "ticks",
                    adapters: {
                        date: {
                            locale: {
                                code: "de",
                                formatLong: {},
                                localize: {},
                                match: {},
                                options: {
                                    weekStartsOn: 1,
                                    firstWeekContainsDate: 4,
                                },
                            },
                        },
                    },
                    time: {
                        unit: period as TimeUnit,
                        displayFormats: {
                            datetime: "yyyy-MM-dd HH:mm:ss",
                            millisecond: "SSS [ms]",
                            second: "HH:mm:ss a",
                            minute: "HH:mm",
                            hour: "HH:00",
                            day: "dd",
                            week: "ll",
                            month: "MM",
                            quarter: "[Q]Q - YYYY",
                            year: "yyyy",
                        },
                    },
                },
                left: {
                    ...options["left"]?.scale,
                    ...(chartType === "line" ? { stacked: false } : {}),
                    title: {
                        text: "kW",
                        display: false,
                        padding: 5,
                        font: { size: 11 },
                    },
                    beginAtZero: true,
                    position: "left",
                    grid: { display: true },
                    ticks: {
                        ...options["left"]?.ticks,
                        color: "",
                        padding: 5,
                        maxTicksLimit: ChartConstants.NUMBER_OF_Y_AXIS_TICKS,
                    },
                },
            },
        },
    });
    export const LINE_CHART_OPTIONS_TYPE_PERCENTAGE = (
        period: string,
        chartType: "line" | "bar",
        options: {
            [key: string]: {
                scale: { min: number; max: number };
                ticks: { stepSize: number };
            };
        },
        title?: string,
    ): OeChartTester.Dataset.Option => ({
        type: "option",
        options: {
            responsive: true,
            maintainAspectRatio: false,
            interaction: {
                mode: "index",
                intersect: false,
            },
            elements: {
                point: {
                    radius: 0,
                    hitRadius: 0,
                    hoverRadius: 0,
                },
                line: {
                    stepped: false,
                    fill: true,
                },
            },
            datasets: {
                bar: {},
                line: {},
            },
            plugins: {
                colors: {
                    enabled: false,
                },
                legend: {
                    display: true,
                    position: "bottom",
                    labels: {
                        color: "",
                    },
                },
                tooltip: {
                    enabled: true,
                    intersect: false,
                    mode: "index",
                    callbacks: {},
                },
                annotation: { annotations: {} },
                datalabels: {
                    display: false,
                },
            },
            scales: {
                x: {
                    stacked: true,
                    offset: false,
                    type: "time",
                    ticks: {
                        source: "auto",
                        maxTicksLimit: 31,
                    },
                    bounds: "ticks",
                    adapters: {
                        date: {
                            locale: {
                                code: "de",
                                formatLong: {},
                                localize: {},
                                match: {},
                                options: {
                                    weekStartsOn: 1,
                                    firstWeekContainsDate: 4,
                                },
                            },
                        },
                    },
                    time: {
                        unit: period as TimeUnit,
                        displayFormats: {
                            datetime: "yyyy-MM-dd HH:mm:ss",
                            millisecond: "SSS [ms]",
                            second: "HH:mm:ss a",
                            minute: "HH:mm",
                            hour: "HH:00",
                            day: "dd",
                            week: "ll",
                            month: "MM",
                            quarter: "[Q]Q - YYYY",
                            year: "yyyy",
                        },
                    },
                },
                left: {
                    ...options["left"]?.scale,
                    ...(chartType === "line" ? { stacked: false } : {}),
                    title: {
                        text: "%",
                        display: false,
                        padding: 5,
                        font: { size: 11 },
                    },
                    position: "left",
                    grid: { display: true },
                    ticks: {
                        ...options["left"]?.ticks,
                        color: "",
                        padding: 5,
                        maxTicksLimit: ChartConstants.NUMBER_OF_Y_AXIS_TICKS,
                    },
                    beginAtZero: true,
                    type: "linear",
                },
            },
        },
    });
}

describe("PersistencePriority", () => {
    it("#isLessThan", () => {
        expect(PersistencePriority.isLessThan(PersistencePriority.LOW, PersistencePriority.HIGH)).toBe(true);
        expect(PersistencePriority.isLessThan(PersistencePriority.VERY_HIGH, PersistencePriority.HIGH)).toBe(false);
        expect(PersistencePriority.isLessThan(PersistencePriority.HIGH, PersistencePriority.HIGH)).toBe(false);
        // Deliberately bypass the input types to verify missing-priority handling.
        expect(PersistencePriority.isLessThan(null!, PersistencePriority.HIGH)).toBe(false);
        expect(PersistencePriority.isLessThan(undefined!, PersistencePriority.HIGH)).toBe(false);
        expect(PersistencePriority.isLessThan(undefined!, null!)).toBe(false);
    });
});

describe("hasPropertyValue", () => {
    const component = new EdgeConfig.Component("component0", "", true, false, "factoryId", {
        booleanValue: true,
        booleanValueString: "true",
        numberValueStrng: "42",
    });

    it("#booleanValue", () => {
        expect(component.hasPropertyValue("booleanValue", true)).toBeTrue();
    });

    it("#booleanValueString", () => {
        expect(component.hasPropertyValue("booleanValueString", true)).toBeTrue();
    });

    it("#wrongEquals", () => {
        expect(component.hasPropertyValue("booleanValueString", false)).toBeFalse();
    });

    it("#compareWrongTypes", () => {
        expect(component.hasPropertyValue("numberValueStrng", 42)).toBeTrue();
    });
});

describe("getComponentFromOtherComponentsProperty", () => {
    const ess = DummyConfig.Component.ESS_GENERIC_MANAGEDSYMMETRIC("ess0");
    const controller = DummyConfig.Component.CONTROLLER_ESS_EMERGENCY_CAPACITY_RESERVE({
        id: "ctrlEmergencyCapacityReserve0",
        essId: "ess0",
    });

    it("returns the referenced component if the property points to an existing component", () => {
        const config = DummyConfig.from(ess, controller);
        expect(config.getComponentFromOtherComponentsProperty("ctrlEmergencyCapacityReserve0", "ess.id")).toBe(
            config.components["ess0"],
        );
    });

    it("returns null if the other component does not exist", () => {
        const config = DummyConfig.from(ess);
        expect(config.getComponentFromOtherComponentsProperty("unknown0", "ess.id")).toBeNull();
    });

    it("returns null if the property does not exist on the other component", () => {
        const config = DummyConfig.from(ess, controller);
        expect(config.getComponentFromOtherComponentsProperty("ctrlEmergencyCapacityReserve0", "meter.id")).toBeNull();
    });

    it("returns null if the property references a non-existing component", () => {
        const config = DummyConfig.from(controller);
        expect(config.getComponentFromOtherComponentsProperty("ctrlEmergencyCapacityReserve0", "ess.id")).toBeNull();
    });

    it("returns null if the property value is null", () => {
        const controllerWithNullReference: Component = {
            id: "ctrlEmergencyCapacityReserve0",
            alias: "ctrlEmergencyCapacityReserve0",
            factory: DummyConfig.Factory.CONTROLLER_ESS_EMERGENCY_CAPACITY_RESERVE,
            properties: { "ess.id": null },
            channels: {},
        };
        const config = DummyConfig.from(ess, controllerWithNullReference);
        expect(config.getComponentFromOtherComponentsProperty("ctrlEmergencyCapacityReserve0", "ess.id")).toBeNull();
    });
});

describe("EdgeConfig", () => {
    it("filters enabled components by factory and nature", () => {
        const enabledControllerId = "ctrl1";
        const factory = DummyConfig.Factory.CONTROLLER_ESS_TIME_OF_USE_TARIFF;
        const config = DummyConfig.from(
            {
                id: "ctrl0",
                alias: "",
                factory,
                properties: { enabled: false },
            },
            {
                id: enabledControllerId,
                alias: "",
                factory,
                properties: { enabled: true },
            },
        );

        expect(config.getEnabledComponentsByFactory(factory.id).map((c) => c.id)).toEqual([enabledControllerId]);
        expect(config.getFirstEnabledComponentByFactory(factory.id)?.id).toBe(enabledControllerId);
        expect(config.getFirstEnabledComponentByFactory("Controller.Ess.FixActivePower")).toBeNull();
        expect(
            config.getEnabledComponentsImplementingNature("io.openems.edge.controller.api.Controller").map((c) => c.id),
        ).toEqual([enabledControllerId]);
    });
});
