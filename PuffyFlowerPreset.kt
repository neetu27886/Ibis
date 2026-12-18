package com.ibiscoach.assistant

object PuffyFlowerPreset {
    fun getSteps(): List<DrawingStep> = listOf(
        // 1. Ful er shape banano
        DrawingStep(1, "Ruler icon click", "Upar dan diker Ruler icon (pencil er pasher ta) click koro.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(2, "Symmetry Ruler (5-vag)", "Symmetry Ruler ON kore 5 vag wala icon ta select koro.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(3, "Brush 40.6px", "Baa dik theke Brush select kore size 40.6px set koro.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(4, "Draw 1 petal", "Ekta petal ako, symmetry te auto 5 ta petal hoye jabe.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(5, "Bucket fill flower", "Baa dik theke Bucket niye ful er majhkhane halka badami/holud (#E8C98E) fill koro.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(6, "Symmetry Ruler OFF", "Abar Ruler icon > Symmetry Ruler OFF koro.", StepActionType.GUIDE_ONLY, emptyList()),

        // 2. Ful e mota border deya
        DrawingStep(7, "FX Filter open", "Baa dik theke FX Filter click koro.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(8, "Style > Stroke (Both)", "Niche Style tab > Stroke (Both) click koro.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(9, "Stroke settings", "Reference: Lower Layer, Outer Width: 30px, Inner Width: 2px, Anti-aliasing: 1.9px, Color: Garho badami (#6B3E26).", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(10, "Apply Stroke", "Upar dan dike Tick click koro.", StepActionType.GUIDE_ONLY, emptyList()),

        // 3. Majhkhane gol faka banano
        DrawingStep(11, "New Layer", "Niche Layer icon > + diye new layer nao.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(12, "Symmetry Ruler ON", "Abar Symmetry Ruler ON koro.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(13, "Draw Circle", "Special Pen / Shape tool diye majhkhane choto Circle ako, Edit shape diye size thik koro.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(14, "Fill Circle border", "Bucket diye circle border ta badami (#5A321E) fill koro.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(15, "Erase center (Donut)", "Boro Eraser niye majher ongsho muche donut er moto faka koro.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(16, "Symmetry Ruler OFF", "Symmetry Ruler OFF koro.", StepActionType.GUIDE_ONLY, emptyList()),

        // 4. Pata banano
        DrawingStep(17, "New Layer (Leaf)", "Patar jonno notun layer nao.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(18, "Brush 6.9px leaf", "Brush size 6.9px, sobuj color (#6BAA5B) niye upore ekta pata ako.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(19, "Fill leaf", "Bucket diye pata fill koro.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(20, "Duplicate leaf", "Patar layer ta Duplicate koro.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(21, "Transform 2nd leaf", "2nd pata Transform kore 98°-116° ghurao, choto kore niche dan dike boshao, Tick dao.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(22, "Leaf vein (Brush 34px)", "Brush 34px niye patar majhe halka sobuj (#9BD07D) dag/vein ako.", StepActionType.GUIDE_ONLY, emptyList()),

        // 5. Asol 3D Puffy effect
        DrawingStep(23, "Select flower layer", "Layer panel khule ful er layer select koro.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(24, "FX > Style > Relief HQ", "FX Filter > Style > Relief HQ click koro.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(25, "Relief HQ settings", "Flatness 16%, Height 73%, Smoothness 146%, Metallic 0%, Roughness 24%, Reflectance 45%, Highlight Size 40%, Ambient Intensity 24%.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(26, "Run Ray Tracing", "Run Ray Tracing click kore Tick dao. Pata teo same Relief HQ dao.", StepActionType.GUIDE_ONLY, emptyList()),

        // 6. Ful copy kore wallpaper sajano
        DrawingStep(27, "Merge/Duplicate flower", "Ful + pata layer gulo Merge/Duplicate koro.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(28, "Flower 2 (Top-left)", "Transform: Size 79%, Rotate -38°, upore baa dike boshao.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(29, "Flower 3 (Right big)", "Duplicate + Transform: Size 133%, Rotate -159°, dan dike boshao.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(30, "Total 5 flowers", "Abar duplicate kore niche baa dike o khali jaygay mot 5 ta ful boshao.", StepActionType.GUIDE_ONLY, emptyList()),

        // 7. Khali jaygay choto pata
        DrawingStep(31, "Small leaves (6.9px)", "New layer > Brush 6.9px diye khali jaygay choto pata ako.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(32, "Fill small leaves", "Bucket diye sobuj (#6BAA5B) fill koro.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(33, "Relief HQ on leaves", "Oi layer eo FX > Style > Relief HQ same setting diye Run Ray Tracing.", StepActionType.GUIDE_ONLY, emptyList()),

        // 8. Background eo 3D effect
        DrawingStep(34, "Select Background", "Sobar niche Background layer select koro.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(35, "Fill Cream BG", "Bucket diye halka cream (#F6F0E1) fill koro.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(36, "Merge all layers", "Sob layer Merge kore 1 ta layer banao.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(37, "Open Relief HQ", "Abar FX Filter > Style > Relief HQ click koro.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(38, "Final BG Relief HQ", "Flatness 12%, Height 78%, Smoothness 157%, Metallic 0%, Roughness 24%, Reflectance 45%, Highlight Size 40%.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(39, "Run Ray Tracing", "Run Ray Tracing > Tick click koro.", StepActionType.GUIDE_ONLY, emptyList()),

        // 9. Last color change
        DrawingStep(40, "Adjust Color > HSL", "FX Filter > Adjust Color > Hue Saturation Lightness click koro.", StepActionType.GUIDE_ONLY, emptyList()),
        DrawingStep(41, "Final Hue 30°", "Hue: 30°, Saturation: 0%, Lightness: 0% rekhe Tick dao. Done!", StepActionType.GUIDE_ONLY, emptyList())
    )
}
