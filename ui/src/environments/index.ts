import { EnvironmentProviders } from "@angular/core";
import { TranslateService } from "@ngx-translate/core";
import type { UpdateableState } from "src/app/edge/settings/system/jsonrpc/getUpdateables";
import { EdgeConfig } from "src/app/shared/shared";
import { Filter } from "../app/index/filter/filter.component";
import { DefaultTypes } from "../app/shared/type/defaulttypes";
export { environment } from "./dummy";

export type Theme = "OpenEMS" | "FENECON" | "FENECONBeta" | "Heckert";

/** Edge login form variant. Only evaluated for backend "OpenEMS Edge"; Backend always uses username+password. */
export type EdgeLogin = "PasswordOnly" | "UsernameAndPassword";
export type BaseMeta = Pick<Environment, "icons" | "api" | "links" | "images">;

export interface Environment {
    readonly theme: Theme;

    readonly uiTitle: string;
    readonly uiTitleShort: string;
    readonly edgeShortName: string;
    readonly edgeLongName: string;

    readonly url: string;
    readonly backend: DefaultTypes.Backend;
    readonly edgeLogin: EdgeLogin;

    readonly production: boolean;
    debugMode: boolean;

    readonly docsUrlPrefix: string;
    readonly api: {
        readonly SYSTEM_OUTAGE: string | null;
        readonly CHANGELOG: {
            readonly REMOTE: string;
            readonly LOCAL: string;
        };
    };
    readonly icons: {
        readonly COMMON: {
            readonly USER: string;
            readonly USER_FILLED: string;
            readonly SETTINGS: string;
            readonly COCKPIT: string;
            readonly COCKPIT_FILLED: string;
            readonly FAVORITES: string;
            readonly FAVORITES_FILLED: string;
            readonly CONSUMPTION: string;
            readonly SELFCONSUMPTION: string;
            readonly GENERATOR: string;
            readonly GRID: string;
            readonly GRID_STORAGE: string;
            readonly GRID_RESTRICTION: string;
            readonly MEGAFON: string;
            readonly OFFGRID: string;
            readonly PRODUCTION: string;
            readonly STORAGE: string;
            readonly SCHEDULE: string;
            readonly SCHEDULE_FILLED: string;

            readonly WEATHER: {
                readonly CLEAR_DAY: string;
                readonly CLEAR_NIGHT: string;
                readonly PARTLY_CLOUDY_DAY: string;
                readonly PARTLY_CLOUDY_NIGHT: string;
                readonly THUNDERSTORM: string;
                readonly WEATHER_CLOUDY: string;
                readonly WEATHER_FOGGY: string;
                readonly WEATHER_MIX: string;
                readonly WEATHER_RAINY: string;
                readonly WEATHER_SNOWY: string;
                readonly SUNSHINE_DURATION: string;
                readonly HELP: string;
            };
            readonly OFFLINE: {
                readonly CLOUD_OFFLINE_OUTLINE: string;
            };
            readonly TIME_OF_USE: {
                readonly TIME_OF_USE: string;
                readonly TIME_OF_USE_THIN: string;
            };
        };
        readonly COMPONENT: {
            readonly HEATPUMP: string;
            readonly EVCS: string;
            readonly EVCS_PHASE_SWITCHING_1: string;
            readonly EVCS_PHASE_SWITCHING_3: string;
            readonly HEATING_ELEMENT: string;
        };
        readonly STATUS: {
            readonly CHECKMARK: string;
            readonly ERROR: string;
            readonly WARNING: string;
            readonly INFO: string;
        };
        readonly ENERGY_JOURNEY: string | null;
        readonly ENERGY_JOURNEY_FILLED: string | null;
        readonly BATTERY_EXTENSION: string | null;
        readonly WRAP_UP: string | null;
    };
    readonly images: {
        readonly EVSE: {
            readonly KEBA_P30: string | null;
            readonly KEBA_P40: string | null;
            readonly HARDY_BARTH: string | null;
            readonly HARDY_BARTH_CPH1: string | null;
            readonly ALPITRONIC: string | null;
            readonly MENNEKES: string | null;
            readonly VOLTIE: string | null;
            readonly ALFEN: string | null;
            readonly SIMULATOR: string | null;
        };
        readonly LOGO: {
            readonly DARK: string | null;
            readonly LIGHT: string | null;
        };
        readonly HEAT: {
            readonly ASKOMA: {
                readonly HEATING_ELEMENT: string | null;
            };
            readonly MYPV: {
                readonly HEATING_ELEMENT: string | null;
            };
        };
    };
    readonly links: {
        readonly DOWNLOAD: {
            readonly INSTALLATION: {
                readonly HOME: {
                    readonly AVU_BOX: string | null;
                    readonly MPPT: {
                        readonly HOME_6_10: Record<1 | 2, string | null>;
                        readonly HOME_10_15: Record<1 | 2 | 3, string | null>;
                        readonly HOME_20: Record<1 | 2, string | null>;
                        readonly HOME_30: Record<1 | 2 | 3, string | null>;
                    };
                };
                readonly COMMERCIAL: {
                    readonly COMMERCIAL_50: {
                        readonly MPPT: Record<1 | 2 | 3 | 4, string | null>;
                    };
                    readonly COMMERCIAL_100: {
                        readonly BATTERY_INPUT_1: string | null;
                        readonly BATTERY_INPUT_2: string | null;
                        readonly MPPT: Record<1 | 2 | 3 | 4 | 5 | 6 | 7 | 8, string | null>;
                    };
                    readonly STS_BOX: string | null;
                };
                readonly SHARED: {
                    readonly FEED_IN_LIMITATION: {
                        readonly DYN_EXTERNAL_LIMITATION: string | null;
                        readonly EXTERNAL_LIMITATION: string | null;
                    };
                };
            };
        };
        readonly REDIRECT: {
            readonly COMMON_STORAGE: string | null;
            readonly COMMON_AUTARCHY: string | null;
            readonly COMMON_CONSUMPTION: string | null;
            readonly COMMON_GRID: string | null;
            readonly COMMON_PRODUCTION: string | null;
            readonly COMMON_SELFCONSUMPTION: string | null;
            readonly OFFLINE_INSTRUCTIONS: string | null;

            readonly CONTROLLER_CLEVER_PV: string | null;
            readonly CONTROLLER_CHP_SOC: string;
            readonly CONTROLLER_ESS_TIME_OF_USE_TARIFF: string;
            readonly CONTROLLER_ESS_GRID_OPTIMIZED_CHARGE: string;
            readonly CONTROLLER_IO_HEAT_PUMP_SG_READY: string;
            readonly CONTROLLER_IO_HEATING_ELEMENT: string;
            readonly CONTROLLER_HEAT_ASKOMA: string | null;
            readonly CONTROLLER_HEAT_MYPV: string | null;
            readonly CONTROLLER_IO_CHANNEL_SINGLE_THRESHOLD: string;
            readonly CONTROLLER_IO_FIX_DIGITAL_OUTPUT: string;
            readonly CONTROLLER_API_MODBUSTCP_READ: string;
            readonly CONTROLLER_API_MODBUSTCP_READWRITE: string;
            readonly CONTROLLER_API_REST_READ: string;
            readonly CONTROLLER_API_REST_READWRITE: string;
            readonly CONTROLLER_SYMMETRIC_PEAKSHAVING: string | null;
            readonly CONTROLLER_ASYMMETRIC_PEAKSHAVING: string | null;
            readonly CONTROLLER_TIMESLOT_PEAKSHAVING: string | null;

            readonly EVCS_KEBA: string | null;
            readonly EVCS_HARDY_BARTH: string | null;
            readonly EVCS_MENNEKES: string | null;
            readonly EVSE_ALFEN: string | null;
            readonly EVCS_GO_E: string | null;
            readonly EVCS_IES: string | null;
            readonly EVCS_ALPITRONIC_HYPER: string | null;
            readonly SETTINGS_ALERTING: string | null;
            readonly SETTINGS_NETWORK_CONFIGURATION: string | null;
            readonly WEATHER_WIDGET: string | null;
            readonly SYSTEM: {
                readonly INDUSTRIAL_S_MANUAL: string | null;
                readonly INDUSTRIAL_M_MANUAL: string | null;
                readonly INDUSTRIAL_L_OVERVIEW: string | null;
                readonly INDUSTRIAL_XL_MANUAL: string | null;
            };
            readonly WARRANTY: {
                readonly HOME_GUARANTEE_CONDITIONS: {
                    readonly EN: string;
                    readonly DE: string;
                };
                readonly COMMERCIAL_50_GEN3_GUARANTEE_CONDITIONS: {
                    readonly EN: string;
                    readonly DE: string;
                };
                readonly COMMERCIAL_92_GUARANTEE_CONDITIONS: {
                    readonly EN: string;
                    readonly DE: string;
                };
                readonly COMMERCIAL_100_GUARANTEE_CONDITIONS: {
                    readonly EN: string;
                    readonly DE: string;
                };
            };
        };
        readonly DATA_PROTECTION: string | null;
        /** Gets the link to the General Terms and Conditions (GTC) for the given language. */
        GTC: (language: string) => string | null;
        readonly FORGET_PASSWORD: string;
        readonly EVCS: string | null;

        readonly EVCS_CLUSTER: string;

        readonly METER: {
            readonly SOCOMEC: string;
            readonly KDK: string;
        };

        readonly MANUALS: {
            readonly SYSTEM: {
                readonly HOME: {
                    readonly HOME_10: string;
                    readonly HOME_20_30: string;
                    readonly HOME_GEN_2: string;
                };
                readonly COMMERCIAL: {
                    readonly COMMERCIAL_30: string;
                    readonly COMMERCIAL_50_GEN_1: string;
                    readonly COMMERCIAL_50_GEN_3: string;
                    readonly COMMERCIAL_92: string;
                    readonly COMMERCIAL_92_CLUSTER: string;
                    readonly COMMERCIAL_100: string;
                };
                readonly INDUSTRIAL?: {
                    S: string;
                    L: string;
                };
            };

            readonly RIPPLE_CONTROL: {
                readonly HOME_10_GEN_1: string;
                readonly HOME_GEN_2: string;
                readonly HOME_20_30: string;
                readonly COMMERCIAL_50_GEN_3: string;
            };

            readonly AVU: string;
        };

        APP_CENTER: {
            /**
             * Gets the image url of an OpenemsApp.
             *
             * The current order of the displayed image of an app is: Image from edge -> Image from Url -> No image just
             * the app name
             *
             * @param language The currently used language; can be obtained with {@link TranslateService#getCurrentLang}
             * @param appId The appId of the image
             * @returns The url of the image or null if not provided
             */
            APP_IMAGE: (language: string, appId: string) => string | null;
        };
        APP: {
            ANDROID: string | null;
            IOS: string | null;
        };
        readonly ENERGY_JOURNEY: {
            readonly HOME_10: {
                readonly DE: string;
                readonly EN: string;
            };
            readonly HOME_6_10_15: {
                readonly DE: string;
                readonly EN: string;
            };
            readonly HOME_20_30: {
                readonly DE: string;
                readonly EN: string;
            };
        };
        SYSTEM: {
            INDUSTRIAL_S: string;
            INDUSTRIAL_L: string;
        };
    };
    readonly PRODUCT_TYPES: (translate: TranslateService) => Filter | null;
    readonly ENVIRONMENT_PROVIDERS: EnvironmentProviders[];
    readonly CLEANED_FACTORIES: (config: EdgeConfig) => EdgeConfig["factories"];
    readonly CLEANED_UPDATEABLES: (updateables: UpdateableState[]) => UpdateableState[];
}

/*
 * Return the proper websocket scheme ("ws" or "wss") depending on whether the page is accessed via HTTP or HTTPS.
 */
export function getWebsocketScheme(protocol: string = window.location.protocol): string {
    return protocol === "https:" ? "wss" : "ws";
}
