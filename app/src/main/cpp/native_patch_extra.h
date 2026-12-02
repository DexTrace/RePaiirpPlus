#pragma once
#include <cstdint>
#include <string>
#include <vector>

// Neutralize exported FUNC/GNU_IFUNC symbols whose name contains token
// by patching entry to RET (AArch64/ARM32 basic). Returns number of patched symbols.
int neutralizeExportFunctionsByNameToken(std::vector<uint8_t>& buf, const std::string& token);

// Advanced PairIP-focused native patching in C++:
// - defang DT_NEEDED names containing "pairip"
// - in-place string/marker patches (ExecuteProgram, pairip, licensecheck, proc maps, etc.)
// - neutralize exports/JNI_OnLoad/ExecuteProgram by patching prologue to RET
// - zero .init_array entries and disable DT_INIT where safely resolvable
// Returns total changes applied.
int advancedPairipPatch(std::vector<uint8_t>& buf);
