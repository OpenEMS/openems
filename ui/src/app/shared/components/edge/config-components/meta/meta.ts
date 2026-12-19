import type { Currency } from "../../../../shared";
import { EdgeComponent } from "../../edge-component";
import type { EdgeConfig } from "../../edgeconfig";

export type MetaEnvironment = "STABLE" | "BETA";
export type MetaEnvironmentStatus = "STABLE" | "BETA_MANUAL" | "BETA_ENFORCED";

export class MetaComponent extends EdgeComponent {
    private longitude: number | null = null;
    private latitude: number | null = null;
    private currency: Currency.Code | null = null;
    private environment: MetaEnvironment | null = null;
    private environmentStatus: MetaEnvironmentStatus | null = null;
    private placeName: string | null = null;

    constructor(config: EdgeConfig | null) {
        const component = config?.getComponentSafelyOrDefault("_meta") ?? new EdgeComponent();
        super(
            component.id,
            component.alias,
            component.isEnabled,
            false,
            component.factoryId,
            component.properties,
            component.channels,
        );
        this.longitude = this.getPropertyFromComponent<number>("longitude");
        this.latitude = this.getPropertyFromComponent<number>("latitude");
        this.currency = this.getPropertyFromComponent<Currency.Code>("currency");
        this.environment = this.getPropertyFromComponent<MetaEnvironment>("environment");
        this.environmentStatus = this.getPropertyFromComponent<MetaEnvironmentStatus>("environmentStatus");
        this.placeName = this.getPropertyFromComponent<string>("placeName");
    }

    public getCoordinates(): { longitude: number | null; latitude: number | null } {
        return { longitude: this.longitude, latitude: this.latitude };
    }

    public hasValidCoordinates(): boolean {
        return (
            this.latitude != null &&
            this.longitude != null &&
            this.latitude >= -90 &&
            this.latitude <= 90 &&
            this.longitude >= -180 &&
            this.longitude <= 180
        );
    }

    public getCurrency(): Currency.Code | null {
        return this.currency;
    }

    public getEnvironment(): MetaEnvironment | null {
        return this.environment;
    }

    public getEnvironmentStatus(): MetaEnvironmentStatus | null {
        return this.environmentStatus;
    }

    public isBeta(): boolean {
        return (
            this.environment === "BETA" ||
            this.environmentStatus === "BETA_MANUAL" ||
            this.environmentStatus === "BETA_ENFORCED"
        );
    }

    public isEssChargeFromGridAllowed(): boolean {
        return this.hasPropertyValue("isEssChargeFromGridAllowed", true);
    }

    public getPlaceName(): string | null {
        return this.placeName;
    }
}
