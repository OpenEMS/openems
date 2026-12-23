import { TranslateService } from "@ngx-translate/core";
import { Theme } from "src/app/edge/history/shared";
import { environment } from "src/environments";

import { NavigationId, NavigationTree } from "../components/navigation/shared";
import { EdgeConfig } from "../shared";
import { Language } from "../type/language";

import { Role } from "../type/role";
import { AuthenticateResponse } from "./response/authenticateResponse";

export type Edges = [
    {
        id: string;
        comment: string;
        producttype: string;
        version: string;
        role: "admin" | "installer" | "owner" | "guest";
        isOnline: boolean;
        lastmessage: Date;
        firstSetupProtocol: Date | null;
    },
];

export enum UserSettings {
    ANNUAL_REVIEW = "annualReview",
    CAPACITOR_TEST = "capacitorTest",
    HAS_PORTAL_ACCESS = "hasPortalAccess",
    IS_DEVELOPER = "isDeveloper",
    IS_MY_FENECON_TEST_USER = "isMyFeneconTestUser",
    IS_SERVICE_USER = "isServiceUser",
    JSON_RPC_TEST = "jsonrpcTest",
    SHOW_ASSISTANT = "showAssistant",
    THEME = "theme",
    TUTORIAL_STATE = "tutorialState",
    USE_NEW_UI = "useNewUI",
}

/** Stored result of the guided navigation tour. */
export interface TutorialState {
    state: "completed" | "skipped";
    /** UI version the tour was finished or dismissed with; steps of a newer version start the tour automatically again. */
    uiVersion: string;
}

export interface UserSettingsMap {
    annualReview: string[];
    capacitorTest: string | number | boolean | string[];
    hasPortalAccess: boolean;
    isDeveloper: boolean;
    isMyFeneconTestUser: boolean;
    isServiceUser: boolean;
    jsonrpcTest: string | number | boolean | string[];
    showAssistant: boolean;
    theme: string | number | boolean | string[];
    tutorialState: TutorialState;
    useNewUI: boolean;
}

export class User {
    constructor(
        public id: string,
        public name: string,
        public globalRole: "admin" | "installer" | "owner" | "guest",
        public language: string | null,
        public hasMultipleEdges: boolean,
        public settings: Partial<UserSettingsMap>,
    ) {}

    // TODO this should eventually replace `language: string | null`
    get asLanguage(): Language | null {
        return Language.getByKey(this.language);
    }

    /**
     * Converts the authenticate response user to a real user
     *
     * @param user The user
     * @returns The user if passed User is valid, else null
     */
    public static from(user: AuthenticateResponse["result"]["user"]): User | null {
        if (user == null) {
            return null;
        }
        return new User(
            user.id,
            user.name,
            user.globalRole ?? "guest",
            user.language ?? null,
            user.hasMultipleEdges ?? false,
            user.settings ?? {},
        );
    }

    /**
     * Gets the current theme from user settings
     *
     * @returns The theme if existing, else null
     */
    public getThemeFromSettings(): Theme | null {
        if (environment.backend === "OpenEMS Edge") {
            return (localStorage.getItem("THEME") as Theme) ?? null;
        }

        if ("theme" in this.settings) {
            return this.settings["theme"] as Theme;
        }

        return null;
    }

    /**
     * Checks if new ui is activated from user settings
     *
     * @returns True if new ui is activated, else false
     */
    public getUseNewUIFromSettings(): boolean {
        if (UserSettings.USE_NEW_UI in this.settings) {
            return this.settings[UserSettings.USE_NEW_UI] as boolean;
        }

        return false;
    }

    /**
     * Checks if ANNUAL_REVIEW (aka Wrap-Up) is activated from user settings
     *
     * @returns True if new ui is activated, else false
     */
    public getAnnualReviewFromSettings(): string[] {
        if (UserSettings.ANNUAL_REVIEW in this.settings) {
            return this.settings[UserSettings.ANNUAL_REVIEW] as string[];
        }

        return [];
    }

    public isAtLeast(role: Role) {
        return Role.isAtLeast(this.globalRole, role);
    }

    public isAtMost(role: Role) {
        return Role.isAtMost(this.globalRole, role);
    }

    public getNavigationTree(
        navigationTree: NavigationTree,
        translate: TranslateService,
        components: { [id: string]: EdgeConfig.Component },
    ) {
        const showNewUI = navigationTree != null || this.getUseNewUIFromSettings();
        if (!showNewUI) {
            return;
        }
        navigationTree.setChild(
            NavigationId.LIVE,
            new NavigationTree(
                NavigationId.HISTORY,
                { baseString: "history" },
                { name: "stats-chart-outline" },
                translate.instant("GENERAL.HISTORY"),
                "label",
                [],
                null,
            ),
        );
    }
}
