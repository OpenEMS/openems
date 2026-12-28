import { Injector } from "@angular/core";
import { TranslateService } from "@ngx-translate/core";
import { Role } from "../../type/role";
import { OeSet } from "../../type/set";
import { TEnumKeys, TPartialBy } from "../../type/utility";
import { Icon, Widget, WidgetClass } from "../../type/widget";
import { ArrayUtils } from "../../utils/array/array.utils";
import { Edge } from "../edge/edge";
import { EdgeConfig } from "../edge/edgeconfig";
import { Name } from "../shared/name";

export enum NavigationId {
    SCHEDULE = "schedule",
    LIVE = "live",
    HISTORY = "history",
    FORECAST = "forecast",
    ROOT = "root",
    FAVORITES = "favorites",
}

export enum AvailableScope {
    LOCAL = "LOCAL",
    LIVE_AND_OVERVIEW = "LIVE_AND_OVERVIEW",
}

export enum PageFilterMode {
    HIDE = "HIDE",
    SHOW = "SHOW",
}

export type PageFilterRule = {
    navigationId: NavigationTree["id"];
    mode: PageFilterMode;
};

export enum PageFilterCombineMode {
    ALL = "ALL",
    ANY = "ANY",
}

export type PageFilterSet = {
    combine: PageFilterCombineMode;
    rules: PageFilterRule[];
};

type IconColor =
    | "primary"
    | "secondary"
    | "tertiary"
    | "success"
    | "danger"
    | "medium"
    | "light"
    | "dark"
    | "warning"
    | "normal"
    | "production";

export type PartialedIcon = TPartialBy<
    Pick<Omit<Icon, "size" | "color"> & { color: IconColor }, "color" | "name">,
    "color"
> & {
    filledName?: string;
};

export type NavigationTreeOptions = {
    showOrder?: "VERY_HIGH" | "HIGH" | "LOW" | "HIDE";
    availableScope?: AvailableScope.LOCAL | AvailableScope.LIVE_AND_OVERVIEW;
    pageFilter?: PageFilterSet | null;
    customLink?: string | null;
    isCommonWidget?: boolean;
    accordionOpenedOnDefault?: boolean;
    tourId?: string | null;
    hideFavorite?: boolean;
    callback?: (this: NavigationTree, injector: Injector) => Promise<unknown>;
};

export class NavigationTree {
    public showOrder: NavigationTreeOptions["showOrder"];
    public availableScope: NavigationTreeOptions["availableScope"];
    public pageFilter: NavigationTreeOptions["pageFilter"];
    public customLink: NavigationTreeOptions["customLink"];
    public isCommonWidget: NavigationTreeOptions["isCommonWidget"];
    public accordionOpenedOnDefault: NavigationTreeOptions["accordionOpenedOnDefault"];
    public tourId: NavigationTreeOptions["tourId"];
    public hideFavorite: NavigationTreeOptions["hideFavorite"];
    public callback: NavigationTreeOptions["callback"];

    constructor(
        // Ids must be unique across the entire navigation tree, including children
        public id: NavigationId | string,
        public routerLink: {
            baseString: string;
            queryParams?: { [key: string]: string };
        },
        public icon: PartialedIcon,
        public label: string | { desktop: string; mobile: string },
        public mode: "icon" | "label" | "hidden",
        public children: NavigationTree[],
        public parent: NavigationTree | null,
        options: NavigationTreeOptions = {},
    ) {
        this.showOrder = options.showOrder ?? "HIGH";
        this.availableScope = options.availableScope ?? AvailableScope.LOCAL;
        this.pageFilter = options.pageFilter ?? null;
        this.customLink = options.customLink ?? null;
        this.isCommonWidget = options.isCommonWidget ?? false;
        this.tourId = options.tourId ?? id;
        this.accordionOpenedOnDefault = options.accordionOpenedOnDefault ?? false;
        this.hideFavorite = options.hideFavorite ?? false;
        this.callback = options.callback ?? (async (injector: Injector) => this);
    }

    /**
     * Creates new navigation tree instance from existing navigation tree object.
     *
     * @param navigationTree
     * @returns The new navigationTree
     */
    public static of(navigationTree: NavigationTree | null): NavigationTree | null {
        if (navigationTree == null) {
            return null;
        }
        return new NavigationTree(
            navigationTree.id,
            navigationTree.routerLink,
            navigationTree.icon,
            navigationTree.label,
            navigationTree.mode,
            navigationTree.children,
            navigationTree.parent,
            {
                showOrder: navigationTree.showOrder,
                availableScope: navigationTree.availableScope,
                pageFilter: navigationTree.pageFilter,
                customLink: navigationTree.customLink,
                isCommonWidget: navigationTree.isCommonWidget,
                tourId: navigationTree.tourId,
                accordionOpenedOnDefault: navigationTree.accordionOpenedOnDefault,
                hideFavorite: navigationTree.hideFavorite,
                callback: navigationTree.callback,
            },
        );
    }

    public static dummy() {
        return new NavigationTree("", { baseString: "" }, { name: "help-outline" }, "", "label", [], null);
    }

    public static findById(tree: NavigationTree | null, id: NavigationId | string): NavigationTree | null {
        if (!tree) {
            return null;
        }

        if (tree.id === id) {
            return tree;
        }

        for (const child of tree.children ?? []) {
            const result = this.findById(child, id);

            if (result) {
                return result;
            }
        }

        return null;
    }

    public static areIdsUnique(
        node: NavigationTree,
        errorMsg: (duplicates: string[]) => string = (duplicates: string[]) => `${duplicates}`,
    ): boolean {
        const absoluteIds = node.getAbsoluteNavigations()?.map((el) => el.id) ?? null;
        if (new OeSet(absoluteIds).size !== absoluteIds.length) {
            const duplicateNodes = ArrayUtils.findDuplicates(absoluteIds, (a, b) => a === b);
            throw new Error(errorMsg(duplicateNodes));
        }

        return true;
    }

    public static findNodeByAbsoluteTree(tree: NavigationTree | null, absoluteId: string): NavigationTree | null {
        if (!tree) {
            return null;
        }

        const absoluteIds = tree.getAbsoluteNavigations();
        for (const node of absoluteIds) {
            if (node.id === absoluteId) {
                return node;
            }
        }

        return null;
    }

    public getAbsoluteNavigations(): NavigationTree[] {
        const ids: NavigationTree[] = [];
        this.buildAbsoluteNavigationTreeIds(this, ids);
        return ids;
    }

    public buildAbsoluteNavigationTreeIds(tree: NavigationTree, ids: NavigationTree[]): void {
        const newNavigationTree = NavigationTree.of(tree);
        if (newNavigationTree == null) {
            return;
        }

        ids.push(newNavigationTree);

        for (const child of tree.children) {
            this.buildAbsoluteNavigationTreeIds(child, ids);
        }
    }

    /**
     * Reorders the navigation tree children by its {@link showOrder} from HIGH to LOW.
     *
     * @param node The node
     * @returns
     */
    public reorderByShowOrder(node: NavigationTree): void {
        if (node == null || !Array.isArray(node.children)) {
            return;
        }

        // First reorder deeper levels
        node.children.forEach((child) => this.reorderByShowOrder(child));

        // Explicit grouping (safer than comparator)
        const veryHigh = node.children.filter((c) => c.showOrder === "VERY_HIGH");
        const high = node.children.filter((c) => c.showOrder === "HIGH");
        const low = node.children.filter((c) => c.showOrder === "LOW");
        const hide = node.children.filter((c) => c.showOrder === "HIDE");

        node.children = [...veryHigh, ...high, ...low, ...hide];
    }

    public getBreadCrumbs(): NavigationTree[] {
        const parents: NavigationTree[] = this.getParents() ?? [];
        parents.push(this);
        return parents;
    }

    public findParentByUrl(currentUrl: string | null): NavigationTree | null {
        /**
         * Converts a relative routerLink to absolute from root node.
         *
         * @param tree The current navigation node
         * @returns A navigationTree
         */
        function convertRelativeToAbsoluteLink(tree: NavigationTree | null): NavigationTree | null {
            /**
             * Builds the absolute link from root node to current node.
             *
             * @param node The current node
             * @returns A update navigation tree
             */
            function buildAbsoluteLink(node: NavigationTree): NavigationTree {
                const segments: (string | null)[] = [];
                const current: NavigationTree | null = node;

                if (node.customLink != null) {
                    node.routerLink.baseString = node.customLink;
                    return node;
                }

                segments.unshift(current.routerLink.baseString);
                segments.unshift(current?.parent?.routerLink.baseString ?? null);

                const routerLink = segments
                    .filter((el) => el != null)
                    .join("/")
                    .replace(/\/+/g, "/");
                node.routerLink.baseString = routerLink;
                return node;
            }

            /**
             * Traverses through the navigation tree.
             *
             * @param node The current node
             */
            function traverse(node: NavigationTree | null): void {
                if (node == null) {
                    return;
                }
                node.routerLink = buildAbsoluteLink(node).routerLink;

                if (node.children) {
                    for (const child of node.children) {
                        traverse(child);
                    }
                }
            }

            traverse(tree);
            return tree;
        }

        /**
         * Gets the navigation id from a navigation tree and current router url
         *
         * @param tree The navigation tree
         * @param url The current router url
         * @returns The navigationId if found, else null
         */

        function findParentNode(tree: NavigationTree | null, url: string | null): NavigationTree | null {
            if (tree == null || url == null) {
                return null;
            }

            function buildRoutes(segments: string[]): string[] {
                const routes: string[] = [];

                for (let i = 1; i < segments.length; i++) {
                    const path = segments.slice(1, i + 1).join("/");
                    routes.push(path);
                }

                return routes;
            }

            const upperMostParent = tree.routerLink.baseString;
            const allRoutes = buildRoutes(url.split("/"))
                .reverse()
                .map((el) => (el.includes(upperMostParent) ? el.slice(el.indexOf(upperMostParent)) : el)); // ["device", "device/fems888", "device/fems888/live"...]
            let resultTree: NavigationTree | null = null;
            for (const entry of allRoutes) {
                if (resultTree != null) {
                    continue;
                }

                function traverse(navigationTree: NavigationTree, segments: string): NavigationTree | null {
                    const urlSegments = navigationTree.routerLink.baseString.split("/");
                    const foundNode = ArrayUtils.containsAll({
                        strings: urlSegments,
                        arr: segments.split("/"),
                    });
                    if (foundNode) {
                        return navigationTree;
                    }

                    for (const child of navigationTree.children) {
                        const result = traverse(child, segments);

                        if (result != null) {
                            return result;
                        }
                    }
                    return null;
                }
                const result = traverse(tree, entry);
                resultTree = result;
            }
            return resultTree;
        }

        if (currentUrl == null) {
            return null;
        }

        const flattenedNavigationTree: NavigationTree | null = convertRelativeToAbsoluteLink(this);
        return findParentNode(flattenedNavigationTree, currentUrl.split("?")[0]);
    }

    public updateNavigationTreeByAbsolutePath(
        root: NavigationTree | null,
        absolutePath: string,
        updateFn: (node: NavigationTree) => void | NavigationTree,
        currentPath: string = "",
    ) {
        if (root == null) {
            return false;
        }
        const fullPath = `${currentPath}${root.routerLink.baseString}`.replace(/\/+/g, "/");

        // Check if this node matches the absolute path exactly
        if (fullPath === absolutePath) {
            const result = updateFn(root);
            if (result instanceof NavigationTree && root.parent) {
                const idx = root.parent.children.findIndex(
                    (c) => c.routerLink.baseString === root.routerLink.baseString,
                );
                if (idx !== -1) {
                    root.parent.children[idx] = result;
                }
            }
            return true;
        }

        // Otherwise, recurse into children
        for (const child of root.children) {
            if (this.updateNavigationTreeByAbsolutePath(child, absolutePath, updateFn, `${fullPath}/`)) {
                return true;
            }
        }

        return false;
    }

    public updateNavigationTree(
        root: NavigationTree,
        path: string[], // list of routerLink.baseString along the path
        updateFn: (node: NavigationTree) => void | NavigationTree, // called when found
        currentPath: string[] = [], // used internally during recursion
    ): NavigationTree {
        const fullPath = [...currentPath, root.routerLink.baseString];

        // Check if we reached the target path
        const isMatch = fullPath.length === path.length && fullPath.every((segment, i) => segment === path[i]);

        if (isMatch) {
            // Apply the update function to this node
            const result = updateFn(root);
            if (result instanceof NavigationTree) {
                // If updateFn returns a new node, replace it in parent's children
                if (root.parent) {
                    const index = root.parent.children.findIndex(
                        (c) => c.routerLink.baseString === root.routerLink.baseString,
                    );
                    if (index !== -1) {
                        root.parent.children[index] = result;
                    }
                }
            }
            return root;
        }

        // Recursively search children
        for (const child of root.children) {
            if (this.updateNavigationTree(child, path, updateFn, fullPath)) {
                return root; // stop when found
            }
        }

        return root;
    }

    public toConstructorParams(): ConstructorParameters<typeof NavigationTree> {
        return [
            this.id,
            this.routerLink,
            this.icon,
            this.label,
            this.mode,
            this.children,
            this.parent,
            {
                showOrder: this.showOrder,
                availableScope: this.availableScope,
                pageFilter: this.pageFilter,
                isCommonWidget: this.isCommonWidget,
                customLink: this.customLink,
                tourId: this.tourId,
                accordionOpenedOnDefault: this.accordionOpenedOnDefault,
                hideFavorite: this.hideFavorite,
            },
        ];
    }

    public getChildren(): NavigationTree[] {
        return this.children?.filter((el) => el != null) ?? [];
    }

    public getAllNavigationNodes(tree: NavigationTree[]): NavigationTree[] {
        const result: NavigationTree[] = [];

        const recursion = (node: NavigationTree) => {
            result.push(node);
            node.children?.forEach(recursion);
        };

        tree.map(recursion);

        return result;
    }

    public getParents(): NavigationTree[] | null {
        let root: NavigationTree | null = this.parent;
        if (root == null) {
            return null;
        }

        const navigationParents: NavigationTree[] | null = [root];
        while (root?.parent) {
            root = root.parent;
            navigationParents.push(root);
        }

        return navigationParents.reverse();
    }

    /**
     * Sets the child for a given parent navigation id
     *
     * @param parentNavigationId The parent navigation id
     * @param childNavigationTree The child navigation tree
     * @info set parent to null for nested children
     */
    public setChildToCurrentNode(childNavigationTree: NavigationTree): NavigationTree {
        const nodeFoundInArr = this.children?.some((child) => child.id === childNavigationTree.id);
        if (nodeFoundInArr) {
            throw new Error(
                `NavigationTree with id '${childNavigationTree.id}' already exists as child of '${this.id}'`,
            );
        }
        this.children = [...this.children, childNavigationTree];
        this.setChild(this.id, childNavigationTree);

        return this.setParentRecursively();
    }

    /**
     * Sets the child for a given parent navigation id
     *
     * @param parentNavigationId The parent navigation id
     * @param childNavigationTree The child navigation tree
     * @info set parent to null for nested children
     */
    public setChild(parentNavigationId: NavigationId | string, childNavigationTree: NavigationTree) {
        this.children = this.getUpdatedNavigationTree(this, parentNavigationId, childNavigationTree)?.children ?? [];
        return this.setParentRecursively();
    }

    /**
     * Sets the child for a given parent navigation id
     *
     * @param parentNavigationId The parent navigation id
     * @param childNavigationTree The child navigation tree
     * @info set parent to null for nested children
     */
    public showHiddenNode(showOrder: typeof this.showOrder = "HIGH") {
        this.showOrder = showOrder;
        return this;
    }

    public getUpdatedNavigationTree(
        tree: NavigationTree,
        navigationId: NavigationId | string,
        newNavigation: NavigationTree,
    ): NavigationTree | null {
        if (!tree) {
            return null;
        }

        if (tree?.id === navigationId) {
            // Initialize
            tree.children ??= [];
            const currentChildren = tree.children.map((child) => (child.id == navigationId ? newNavigation : child));

            if (!currentChildren.some((el) => el.id == newNavigation.id)) {
                currentChildren.push(newNavigation);
            }
            tree.children = currentChildren;
            return tree;
        }

        if (tree && tree.children && tree.children.length > 0) {
            for (const child of tree.children) {
                const result = this.getUpdatedNavigationTree(child, navigationId, newNavigation);
                if (result) {
                    return result;
                }
            }
        }

        return null;
    }

    public updateIconColor(color: IconColor) {
        this.icon.color = color;
    }

    /** Sets the parent for the current navigation tree and all its children recursively */
    public setParentRecursively() {
        function traverse(node: NavigationTree, parent: NavigationTree | null): void {
            if (node.parent == null) {
                node.parent = parent;
            }

            if (node.children == null) {
                return;
            }
            for (const child of node.children) {
                traverse(child, node);
            }
        }

        traverse(this, null);
        return this;
    }
}

export type NavigationNode = {
    id: NavigationId | string;
    routerLink: string;
    icon: Pick<Icon, "name">;
    label: string;
    mode: "icon" | "label";
};

export namespace NavigationConstants {
    /** The widgets classes to show in new navigation */
    export const newClasses: TEnumKeys<typeof WidgetClass>[] = [
        "Common_Autarchy",
        "Common_Selfconsumption",
        "Consumption",
        "Grid",
        "Common_Production",
        "Storage",
    ];

    /** The widget factories to show in new navigation */
    export const newWidgets: Widget["name"][] = [
        "Controller.Io.FixDigitalOutput",
        "System.Fenecon.Industrial.Xl",
        "Controller.Clever-PV",
        "System.Fenecon.Industrial.L",
        "System.Fenecon.Industrial.M",
        "System.Fenecon.Industrial.S",
        "Controller.ChannelThreshold",
        "Controller.IO.HeatingElement",
        "Controller.IO.ChannelSingleThreshold",
        "Controller.Ess.FixActivePower",
        "Controller.Ess.Time-Of-Use-Tariff",
        "Controller.Ess.GridOptimizedCharge",
        "Heat.Askoma",
        "Heat.MyPv.AcThor9s",
        "Controller.Io.HeatPump.SgReady",
        "Controller.Api.ModbusTcp.ReadWrite",
        "Controller.TimeslotPeakshaving",
        "Controller.Symmetric.PeakShaving",
        "Controller.Asymmetric.PeakShaving",
        "Weather.OpenMeteo",
    ];

    export namespace CommonNodes {
        export function SETTINGS(
            translate: TranslateService,
            componentId: string,
            showOrder: NavigationTree["showOrder"] = "LOW",
            children: NavigationTree["children"] = [],
        ) {
            return new NavigationTree(
                componentId + "-settings",
                { baseString: "settings" },
                { name: "settings-outline", color: "medium" },
                translate.instant("MENU.SETTINGS"),
                "label",
                children,
                null,
                { showOrder, hideFavorite: true },
            );
        }
        export function PHASE_ACCURATE(
            translate: TranslateService,
            id: NavigationTree["id"],
            iconColor: NavigationTree["icon"]["color"],
            componentId: string,
            children: NavigationTree["children"] = [],
        ) {
            return new NavigationTree(
                componentId + "-" + id,
                { baseString: id },
                { name: "list-outline", color: iconColor },
                translate.instant("EDGE.HISTORY.PHASE_ACCURATE"),
                "label",
                children,
                null,
                { hideFavorite: true },
            );
        }
        export function CURRENT_AND_VOLTAGE(
            translate: TranslateService,
            edge: Edge,
            componentId: string,
            children: NavigationTree["children"] = [],
        ) {
            return edge.roleIsAtLeast(Role.INSTALLER)
                ? [
                      new NavigationTree(
                          componentId + "-current-voltage",
                          { baseString: "current-voltage" },
                          { name: "flame", color: "danger" },
                          translate.instant("EDGE.HISTORY.CURRENT_AND_VOLTAGE"),
                          "label",
                          children,
                          null,
                          { hideFavorite: true },
                      ),
                  ]
                : [];
        }
        export function HISTORY(translate: TranslateService, componentId: string, children: NavigationTree[] = []) {
            return new NavigationTree(
                componentId + "-history",
                { baseString: "history" },
                { name: "stats-chart-outline", color: "warning" },
                translate.instant("GENERAL.HISTORY"),
                "label",
                children,
                null,
                { hideFavorite: true },
            );
        }
    }
}

/**
 * Utility for creating grouped navigation trees with common sorting and grouping logic. This is used by multiple
 * components that manage collections of similar sub-components.
 */
export namespace GroupedNavigationTreeUtility {
    /**
     * Creates a grouped navigation tree for multiple component instances. Components are sorted by alias (if available)
     * then by component ID.
     *
     * @param groupId Unique identifier for the group
     * @param groupIcon Icon configuration for the group
     * @param groupLabelKey Translation key for the group label
     * @param translate Translation service
     * @param componentIds The component IDs to group
     * @param config Edge configuration
     * @param getChildTreeFn Function that creates individual navigation trees for children
     * @returns Constructor parameters for a grouped NavigationTree, or null if fewer than two valid children
     */
    export function createGroupedNavigationTree(
        groupId: string,
        groupIcon: PartialedIcon,
        groupLabelKey: string,
        groupBaseString: string,
        translate: TranslateService,
        componentIds: EdgeConfig.Component["id"][],
        config: EdgeConfig,
        factoryId: EdgeConfig.Factory["id"],
        getChildTreeFn: (componentId: EdgeConfig.Component["id"]) => NavigationTree | null,
    ): NavigationTree | null {
        const children = componentIds
            .slice()
            .sort((left, right) => compareByAliasThenComponentId(config, left, right))
            .map((componentId) => getChildTreeFn(componentId))
            .filter((child): child is NavigationTree => child != null);

        if (children.length < 2) {
            return null;
        }

        return new NavigationTree(
            groupId,
            { baseString: groupBaseString, queryParams: { factoryId: factoryId } },
            groupIcon,
            translate.instant(groupLabelKey),
            "label",
            children,
            null,
        );
    }

    /**
     * Compares two component IDs by their aliases (if available) then by ID. Used for consistent sorting of component
     * collections.
     *
     * @param config Edge configuration
     * @param leftComponentId First component ID to compare
     * @param rightComponentId Second component ID to compare
     * @returns Comparison result (-1, 0, 1) for sorting
     */
    function compareByAliasThenComponentId(
        config: EdgeConfig,
        leftComponentId: string,
        rightComponentId: string,
    ): number {
        const leftAlias = config.getComponentSafely(leftComponentId)?.alias ?? "";
        const rightAlias = config.getComponentSafely(rightComponentId)?.alias ?? "";
        const aliasComparison = leftAlias.localeCompare(rightAlias);
        if (aliasComparison !== 0) {
            return aliasComparison;
        }

        return leftComponentId.localeCompare(rightComponentId);
    }

    export function getNavigationTreeAsChild(
        translate: TranslateService,
        componentId: EdgeConfig.Component["id"],
        config: EdgeConfig,
        createComponentNavigationTree: (
            componentId: EdgeConfig.Component["id"],
            label: string,
            baseString: string,
            translate: TranslateService,
            config: EdgeConfig,
        ) => NavigationTree,
    ): NavigationTree | null {
        const component = config.getComponentSafely(componentId);
        if (component == null) {
            return null;
        }

        const label = Name.METER_ALIAS_OR_ID(component);
        return createComponentNavigationTree(componentId, label, componentId, translate, config);
    }
}
