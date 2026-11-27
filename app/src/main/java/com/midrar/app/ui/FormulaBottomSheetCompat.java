package com.midrar.app.ui;

import com.midrar.app.data.FormulaItem;
import java.util.ArrayList;
import java.util.List;

public class FormulaBottomSheetCompat {
    public static List<FormulaItem> getAllFormulas() {
        List<FormulaItem> list = new ArrayList<>();
        list.add(new FormulaItem("istighfar_1", "الاستغفار المطلق", "أَسْتَغْفِرُ اللَّهَ", "دواء الذنوب ومفتاح الرزق والسكينة في كل وقت وحين.", 0));
        list.add(new FormulaItem("istighfar_2", "الاستغفار والتوبة", "أَسْتَغْفِرُ اللَّهَ الْعَظِيمَ وَأَتُوبُ إِلَيْهِ", "يُغفر لقائله وإن كانت ذنوبه مثل زبد البحر.", 0));
        list.add(new FormulaItem("istighfar_3", "دعاء المجلس النبوي", "رَبِّ اغْفِرْ لِي وَتُبْ عَلَيَّ إِنَّكَ أَنْتَ التَّوَّابُ الرَّحِيمُ", "كان النبي ﷺ يقوله في المجلس مائة مرة.", 0));
        list.add(new FormulaItem("istighfar_4", "استغفار الاسم الأعظم", "أَسْتَغْفِرُ اللَّهَ الَّذِي لَا إِلَهَ إِلَّا هُوَ الْحَيُّ الْقَيُّومُ وَأَتُوبُ إِلَيْهِ", "من قالها غُفرت له ذنوبه وإن كان فرّ من الزحف.", 0));
        list.add(new FormulaItem("istighfar_sayyid", "سيد الاستغفار", "اللَّهُمَّ أَنْتَ رَبِّي لَا إِلَهَ إِلَّا أَنْتَ، خَلَقْتَنِي وَأَنَا عَبْدُكَ...", "من قالها موقناً بها فمات فهو من أهل الجنة.", 0));
        return list;
    }
}
