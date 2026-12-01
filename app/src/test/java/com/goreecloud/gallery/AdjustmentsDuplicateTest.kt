package com.goreecloud.gallery

import org.junit.Assert.*
import org.junit.Test

class AdjustmentsDuplicateTest {
    private fun media(id: String, bytes: Long) = MediaEntry("content://media/$id",id,"Camera","image/jpeg",1L,bytes,10,10)
    @Test fun wideCropCentered() {
        assertEquals(CropBounds(0,375,4000,2250), aspectCrop(4000,3000,CropRatio.Wide))
    }
    @Test fun portraitCropCentered() {
        assertEquals(CropBounds(875,0,2250,3000), aspectCrop(4000,3000,CropRatio.Portrait))
    }
    @Test fun originalCropUnchanged() {
        assertEquals(CropBounds(0,0,3,7), aspectCrop(3,7,CropRatio.Original))
    }
    @Test fun tinyCropNeverZero() {
        val crop = aspectCrop(1,1,CropRatio.Wide)
        assertEquals(CropBounds(0,0,1,1), crop)
    }
    @Test fun neutralToneIdentity() {
        assertEquals(1f, toneParameters(EditSpec()).first, 0f)
        assertEquals(0f, toneParameters(EditSpec()).second, 0f)
    }
    @Test fun contrastMidpointAndBrightness() {
        val (gain,shift) = toneParameters(EditSpec(contrast=100,brightness=20))
        assertEquals(2f,gain,0f)
        assertEquals(179f,128f*gain+shift,0.001f)
    }
    @Test fun candidatePrefilterUsesDistinctUrisAndSize() {
        val a=media("a",10)
        val b=media("b",10)
        assertEquals(listOf(a,b), duplicateCandidates(listOf(a,a,b,media("c",20),media("d",0))))
    }
    @Test fun digestGroupsRequireMatchingSizeAndDigest() {
        val a=media("a",10); val b=media("b",10)
        val c=media("c",10); val d=media("d",20)
        val key=DuplicateKey(10,"same")
        assertEquals(listOf(listOf(a,b)),duplicateGroups(listOf(a to key,b to key,c to DuplicateKey(10,"other"),d to DuplicateKey(20,"same"))))
    }
    @Test fun duplicateUriAloneIsNotAMatch() {
        val a=media("a",10)
        assertTrue(duplicateGroups(listOf(a to DuplicateKey(10,"x"),a to DuplicateKey(10,"x"))).isEmpty())
    }
}
