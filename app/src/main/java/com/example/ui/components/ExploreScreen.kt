package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CatalogFilter
import com.example.data.model.CatalogItem
import com.example.ui.theme.LocalMudeefColors

@Composable
fun ExploreScreen(
    items: List<CatalogItem>,
    activeFilter: CatalogFilter,
    availableOnly: Boolean,
    searchQuery: String,
    preferArabic: Boolean,
    isSupabaseConfigured: Boolean,
    onFilterChange: (CatalogFilter) -> Unit,
    onToggleAvailableOnly: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onItemClick: (CatalogItem) -> Unit,
    onSelectToCart: (CatalogItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalMudeefColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        if (!isSupabaseConfigured) {
            SupabaseSetupBanner(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = {
                Text(
                    text = stringResource(R.string.hint_search_catalog),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            trailingIcon = if (searchQuery.isNotEmpty()) {
                {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.action_close),
                        )
                    }
                }
            } else {
                null
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                imeAction = ImeAction.Search,
                hintLocales = if (preferArabic) LocaleList("ar,en") else LocaleList("en,ar"),
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = semanticColors.hairline,
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            ),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .testTag("explore_search_input"),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExploreFilterChip(
                label = stringResource(R.string.filter_all),
                selected = activeFilter == CatalogFilter.ALL,
                onClick = { onFilterChange(CatalogFilter.ALL) },
                modifier = Modifier.testTag("explore_filter_all"),
            )
            ExploreFilterChip(
                label = stringResource(R.string.filter_restaurants),
                selected = activeFilter == CatalogFilter.RESTAURANTS,
                onClick = { onFilterChange(CatalogFilter.RESTAURANTS) },
                modifier = Modifier.testTag("explore_filter_restaurants"),
            )
            ExploreFilterChip(
                label = stringResource(R.string.filter_meals),
                selected = activeFilter == CatalogFilter.MEALS,
                onClick = { onFilterChange(CatalogFilter.MEALS) },
                modifier = Modifier.testTag("explore_filter_meals"),
            )
            ExploreFilterChip(
                label = stringResource(R.string.filter_services),
                selected = activeFilter == CatalogFilter.SERVICES,
                onClick = { onFilterChange(CatalogFilter.SERVICES) },
                modifier = Modifier.testTag("explore_filter_services"),
            )
            ExploreFilterChip(
                label = stringResource(R.string.filter_available_only),
                selected = availableOnly,
                isAccent = true,
                onClick = onToggleAvailableOnly,
                modifier = Modifier.testTag("explore_filter_available"),
            )
        }

        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.empty_catalog_title),
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.empty_catalog_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(
                    items = items,
                    key = { it.id },
                ) { item ->
                    CatalogItemCard(
                        item = item,
                        preferArabic = preferArabic,
                        onClick = { onItemClick(item) },
                        onSelectToCart = onSelectToCart,
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
    }
}

@Composable
private fun ExploreFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isAccent: Boolean = false,
) {
    val semanticColors = LocalMudeefColors.current
    val bg = when {
        selected && isAccent -> semanticColors.syncContainer
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surface
    }
    val fg = when {
        selected && isAccent -> semanticColors.syncActive
        selected -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val border = when {
        selected && isAccent -> semanticColors.syncActive
        selected -> MaterialTheme.colorScheme.primary
        else -> semanticColors.hairline
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = modifier.defaultMinSize(minHeight = 40.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = fg,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
        )
    }
}
