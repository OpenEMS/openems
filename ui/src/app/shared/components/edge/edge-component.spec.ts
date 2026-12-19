import { EvseChargepoint, P30KebaUdp } from "src/app/edge/live/Controller/Evse/shared/evse-chargepoint";
import { MetaComponent } from "./config-components/meta/meta";
import { EdgeConfig } from "./edgeconfig";
import { DummyConfig } from "./edgeconfig.spec";

describe("EdgeComponent", () => {
    it("copies components using the independent base class", () => {
        const config = DummyConfig.from(DummyConfig.Component.EVSE_CHARGEPOINT_KEBA_UDP("chargePoint0"));
        const source = config.getComponent("chargePoint0");
        const copy = EdgeConfig.Component.of(source);

        expect(copy).toBeInstanceOf(EdgeConfig.Component);
        expect(copy).not.toBe(source);
        expect(copy?.properties).toBe(source.properties);
        expect(EdgeConfig.Component.of(null)).toBeNull();
    });

    it("initializes EVSE subclasses independently of EdgeConfig", () => {
        const config = DummyConfig.from(DummyConfig.Component.EVSE_CHARGEPOINT_KEBA_UDP("chargePoint0"));
        const source = config.getComponent("chargePoint0");
        const chargePoint = EvseChargepoint.getEvseChargepoint(source);

        expect(chargePoint).toBeInstanceOf(P30KebaUdp);
        expect(chargePoint?.component).toBeInstanceOf(EdgeConfig.Component);
        expect(chargePoint?.component.id).toBe(source.id);
        expect(chargePoint?.component.properties).toBe(source.properties);
    });

    it("evaluates MetaComponent.isBeta and isEssChargeFromGridAllowed", () => {
        const betaMetaComponent = DummyConfig.Component.META();
        betaMetaComponent.properties = {
            environment: "BETA",
            isEssChargeFromGridAllowed: true,
        };
        const betaMeta = new MetaComponent(DummyConfig.from(betaMetaComponent));
        expect(betaMeta.isBeta()).toBeTrue();
        expect(betaMeta.isEssChargeFromGridAllowed()).toBeTrue();

        const stableMetaComponent = DummyConfig.Component.META();
        stableMetaComponent.properties = {
            environment: "STABLE",
            environmentStatus: "STABLE",
            isEssChargeFromGridAllowed: false,
        };
        const stableMeta = new MetaComponent(DummyConfig.from(stableMetaComponent));
        expect(stableMeta.isBeta()).toBeFalse();
        expect(stableMeta.isEssChargeFromGridAllowed()).toBeFalse();
    });
});
