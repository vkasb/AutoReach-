package com.example.ui.navigation

object Routes {
    const val ROUTE_CONTACTS = "contacts"
    const val ROUTE_GROUPS = "groups"
    const val ROUTE_GROUP_DETAIL = "group_detail/{groupId}"
    const val ROUTE_CAMPAIGNS = "campaigns"
    const val ROUTE_LOGS = "logs"
    const val ROUTE_PERMISSIONS = "permissions"

    fun groupDetail(groupId: Long): String = "group_detail/$groupId"
}
