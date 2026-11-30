import 'package:flutter/material.dart';

import 'menu_models.dart';

/// Tile border colours, assigned to categories in menu order (spec menu-catalog, "Waiter menu view"). The first three
/// are the former food, drink, and service colours.
const categoryColors = [
  Color(0xFFE65100),
  Color(0xFF1565C0),
  Color(0xFF6A1B9A),
  Color(0xFF2E7D32),
  Color(0xFFC62828),
  Color(0xFF00838F),
  Color(0xFF6D4C41),
  Color(0xFFAD1457),
];

/// Image tiles for the active menu with a category filter. Order taking
/// (task 4.9) reuses this through [onItemTap].
class MenuBrowser extends StatefulWidget {
  const MenuBrowser({
    super.key,
    required this.categories,
    required this.imageUrl,
    this.onItemTap,
  });

  final List<MenuCategoryData> categories;
  final String Function(String path) imageUrl;
  final void Function(MenuItemData item)? onItemTap;

  @override
  State<MenuBrowser> createState() => _MenuBrowserState();
}

class _MenuBrowserState extends State<MenuBrowser> {
  int? _categoryId;

  @override
  Widget build(BuildContext context) {
    final categories = widget.categories;
    if (categories.isEmpty) {
      return const Center(child: Text('The menu is empty.'));
    }
    final selected = categories.where((c) => c.id == _categoryId).toList();
    final shown = selected.isEmpty ? categories : selected;
    final items = [for (final c in shown) ...c.items];
    // By the index in the full list, so a category keeps its colour when it is filtered.
    final colorOf = {
      for (final (i, c) in categories.indexed) c.id: categoryColors[i % categoryColors.length],
    };
    final colors = [
      for (final c in shown)
        for (final _ in c.items) colorOf[c.id]!,
    ];

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          padding: const EdgeInsets.fromLTRB(12, 12, 12, 4),
          child: Row(
            children: [
              _chip('All', null),
              for (final c in categories) _chip(c.name, c.id),
            ],
          ),
        ),
        Expanded(
          child: GridView.builder(
            padding: const EdgeInsets.all(12),
            gridDelegate: const SliverGridDelegateWithMaxCrossAxisExtent(
              maxCrossAxisExtent: 180,
              mainAxisSpacing: 12,
              crossAxisSpacing: 12,
              childAspectRatio: 0.8,
            ),
            itemCount: items.length,
            itemBuilder: (context, i) => MenuTile(
              item: items[i],
              color: colors[i],
              imageUrl: widget.imageUrl,
              onTap: widget.onItemTap == null ? null : () => widget.onItemTap!(items[i]),
            ),
          ),
        ),
      ],
    );
  }

  Widget _chip(String label, int? id) => Padding(
        padding: const EdgeInsets.only(right: 8),
        child: ChoiceChip(
          key: Key('category-chip-${id ?? 'all'}'),
          label: Text(label),
          selected: _categoryId == id,
          onSelected: (_) => setState(() => _categoryId = id),
        ),
      );
}

class MenuTile extends StatelessWidget {
  const MenuTile({super.key, required this.item, required this.imageUrl, this.color, this.onTap});

  final MenuItemData item;

  /// The border colour of the item's category; a neutral outline if null.
  final Color? color;
  final String Function(String path) imageUrl;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final text = Theme.of(context).textTheme;
    return Card(
      key: Key('menu-tile-${item.id}'),
      clipBehavior: Clip.antiAlias,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(12),
        side: color == null
            ? BorderSide(color: Theme.of(context).colorScheme.outlineVariant)
            : BorderSide(color: color!, width: 2),
      ),
      child: InkWell(
        onTap: onTap,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Expanded(
              child: Stack(
                fit: StackFit.expand,
                children: [
                  item.imageUrl == null
                      ? ItemPlaceholder(item: item)
                      : Image.network(
                          // Image URLs are content-addressed and cached by
                          // the browser and Flutter's image cache.
                          imageUrl(item.imageUrl!),
                          fit: BoxFit.cover,
                          errorBuilder: (_, _, _) => ItemPlaceholder(item: item),
                        ),
                ],
              ),
            ),
            Padding(
              padding: const EdgeInsets.fromLTRB(8, 6, 8, 8),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(item.name,
                      style: text.titleSmall, maxLines: 2, overflow: TextOverflow.ellipsis),
                  Text(
                    item.durationMin == null
                        ? 'CHF ${item.price}'
                        : 'CHF ${item.price} · ${item.durationMin} min',
                    key: Key('menu-tile-price-${item.id}'),
                    style: text.bodySmall,
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}

/// Shown in the image area when an item has no image: a neutral image icon,
/// the same for every item (spec menu-catalog, "Item without image").
/// The tile shows the name below it, so it is not repeated here; on small
/// tiles (phones) it would not fit.
class ItemPlaceholder extends StatelessWidget {
  const ItemPlaceholder({super.key, required this.item});

  final MenuItemData item;

  @override
  Widget build(BuildContext context) {
    return Container(
      key: Key('placeholder-${item.id}'),
      color: Theme.of(context).colorScheme.surfaceContainerHighest,
      padding: const EdgeInsets.all(12),
      alignment: Alignment.center,
      child: FittedBox(
        child: Icon(Icons.image_outlined, size: 40, color: Theme.of(context).colorScheme.onSurfaceVariant),
      ),
    );
  }
}
