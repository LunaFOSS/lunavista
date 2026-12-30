package com.lunavista.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

internal object HolidayIcons {
    private fun icon(name: String, data: String) =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = addPathNodes(data), pathFillType = PathFillType.EvenOdd, fill = SolidColor(Color.Black)
        ).build()

    val hanukkiah = icon("Hanukkiah",
        "M11 3H13V11Q13.7 11 13.7 9V6H15V9Q15 12.4 13 12.4V13.3Q16 13 16 9V6H17.4V9Q17.4 14.3 13 14.7V15.5" +
            "Q18.5 15.4 18.5 9V6H20V9Q20 16.5 13 17V18Q21 17.5 21 9V6H22.5V9Q22.5 18.8 13 19.5V20H16V22H8V20H11V19.5" +
            "Q1.5 18.8 1.5 9V6H3V9Q3 17.5 11 18V17Q4 16.5 4 9V6H5.5V9Q5.5 15.4 11 15.5V14.7Q6.6 14.3 6.6 9V6H8V9" +
            "Q8 13 11 13.3V12.4Q9 12.4 9 9V6H10.3V9Q10.3 11 11 11Z")

    val kinara = icon("Kinara",
        "M2 16H22V19H16V21H8V19H2Z M2 8H4V15H2Z M5 8H7V15H5Z M8 8H10V15H8Z M11 6H13V15H11Z " +
            "M14 8H16V15H14Z M17 8H19V15H17Z M20 8H22V15H20Z M12 1Q9 5 12 5T12 1Z")

    val fanous = icon("Fanous",
        "M12 1L14 5L19 8L17 18L12 23L7 18L5 8L10 5Z M8 9H11V17H9.5Z M13 9H16L14.5 17H13Z")

    val koinobori = icon("Koinobori",
        "M2 2H4V22H2Z M5 5C10 2 17 8 23 4L21 8L23 12C17 8 11 14 5 11Z M7 8A1.4 1.4 0 1 0 9.8 8A1.4 1.4 0 1 0 7 8Z " +
            "M5 14C10 12 14 17 19 13L17.5 17L19 20C14 17 10 21 5 19Z M7 16.5A1 1 0 1 0 9 16.5A1 1 0 1 0 7 16.5Z")

    val dove = icon("Dove",
        "M1 17L7 13Q4 11 2 4Q10 5 14 10Q16 5 20 8L23 9L20 10Q18 18 10 16L4 21L5 18Z")

    val apple = icon("Apple",
        "M12 7Q12 1 18 2Q18 7 12 7Z M12 9C-1 2 2 24 10 22Q12 21 14 22C22 24 25 2 12 9Z")
}
