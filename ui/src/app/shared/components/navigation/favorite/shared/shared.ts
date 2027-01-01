import { TranslateService } from "@ngx-translate/core";
import { EnergyJourneyShared } from "src/app/edge/settings/energy-journey/shared/shared";
import { Edge, EdgeConfig } from "src/app/shared/shared";
import { ArrayUtils } from "src/app/shared/utils/array/array.utils";
import { StringUtils } from "src/app/shared/utils/string/string.utils";
import { SharedBottomNavigationBar } from "../../bottom-bar/shared";
import { NavigationId, NavigationTree } from "../../shared";

export namespace SharedFavorite {
    /**
     * Gets the favorite children of the navigation tree based on the edge's favorites settings.
     *
     * @param edge The edge
     * @param navigationTree The navigation tree
     * @param translate The translate service
     * @returns All navigation trees that have been marked as favorites.
     */
    export function getFixedRouteChildren(
        edge: Edge,
        navigationTree: NavigationTree | null,
        translate: TranslateService,
    ): NavigationTree[] {
        if (navigationTree == null) {
            return [];
        }

        const favoritesSettings = edge?.getFavoritesFromSettings();
        const predefinedNodes = SharedFavorite.getPredefinedNodes(translate, edge?.getConfigSignal()(), edge);
        const favoriteIds: string[] = [
            ...(favoritesSettings?.includes ?? []),
            ...(ArrayUtils.removeMatching(predefinedNodes, favoritesSettings?.excludes ?? []) ?? []),
        ];

        const nodesById = indexNonFavoriteNodesById(navigationTree);
        const favoritesRoot = NavigationTree.findById(navigationTree, NavigationId.FAVORITES);

        const seenIds = new Set<string>();
        const favoriteNodes: NavigationTree[] = [];
        for (const favoriteId of favoriteIds) {
            if (seenIds.has(favoriteId)) {
                continue;
            }
            const found = nodesById.get(favoriteId);
            if (found == null) {
                continue;
            }
            seenIds.add(favoriteId);
            favoriteNodes.push(cloneWithFavoritesRouterLink(found, favoritesRoot));
        }

        return favoriteNodes;
    }

    export function getPredefinedNodes(translate: TranslateService, config: EdgeConfig | null, edge: Edge): string[] {
        const historyNodeId = EnergyJourneyShared.historyNavigationTree(translate).id;
        if (config == null) {
            return [historyNodeId];
        }
        const excludedIds = edge?.getFavoritesFromSettings()?.excludes ?? [];
        const consumptionChildren = SharedBottomNavigationBar.getConsumptionChildren(config, edge, translate);

        return [
            historyNodeId,
            ...consumptionChildren.filter((el) => StringUtils.isNotInArr(el.id, excludedIds)).map((el) => el.id),
        ];
    }

    function indexNonFavoriteNodesById(root: NavigationTree): Map<string, NavigationTree> {
        const nodesById = new Map<string, NavigationTree>();
        const visit = (node: NavigationTree): void => {
            if (node.id === NavigationId.FAVORITES) {
                return;
            }
            if (!nodesById.has(node.id)) {
                nodesById.set(node.id, node);
            }
            for (const child of node.children ?? []) {
                visit(child);
            }
        };
        visit(root);
        return nodesById;
    }

    /**
     * Clones a navigation tree subtree with {@link NavigationTree.routerLink.baseString baseString} rewritten to the
     * favorites route so the original tree outside of favorites is not mutated.
     */
    function cloneWithFavoritesRouterLink(node: NavigationTree, parent: NavigationTree | null): NavigationTree {
        const cloned = new NavigationTree(
            node.id,
            {
                ...node.routerLink,
                baseString: StringUtils.replaceSegmentOrElse({
                    path: node.routerLink.baseString,
                    index: 2,
                    replacement: NavigationId.FAVORITES,
                    orElse: node.routerLink.baseString,
                }),
            },
            node.icon,
            node.label,
            node.mode,
            [],
            parent,
            {
                showOrder: node.showOrder,
                availableScope: node.availableScope,
                pageFilter: node.pageFilter,
                customLink: node.customLink,
                isCommonWidget: node.isCommonWidget,
                tourId: `${NavigationId.FAVORITES}-${node.id}`,
                accordionOpenedOnDefault: node.accordionOpenedOnDefault,
                hideFavorite: node.hideFavorite,
                callback: node.callback,
            },
        );
        cloned.children = (node.children ?? []).map((child) => cloneWithFavoritesRouterLink(child, cloned));
        return cloned;
    }
}
