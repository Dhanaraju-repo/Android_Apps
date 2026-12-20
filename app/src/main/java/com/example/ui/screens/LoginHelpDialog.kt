package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.SampleData
import com.example.util.ContactSupportManager

@Composable
fun LoginHelpDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activeApp = SampleData.getActiveApp()
    val clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val config by ContactSupportManager.configState

    var howToLoginExpanded by remember { mutableStateOf(false) }
    var howToSignUpExpanded by remember { mutableStateOf(false) }
    var forgotPasswordExpanded by remember { mutableStateOf(false) }
    var passwordRulesExpanded by remember { mutableStateOf(true) } // Expanded by default matching reference image

    val copyAppName: () -> Unit = {
        val clip = ClipData.newPlainText("App Name", activeApp.name)
        clipboardManager.setPrimaryClip(clip)
        Toast.makeText(context, "App name copied successfully!", Toast.LENGTH_SHORT).show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFFFFFDF8),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Top Header Row with Shield Badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFFEF3C7),
                            border = BorderStroke(1.dp, Color(0xFFFCD34D))
                        ) {
                            Text(
                                text = "Direct Support",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF92400E),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = "Login & Account Help",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF581C87)
                        )
                        Text(
                            text = "Get help for Sign In, Sign Up, Password Reset and other login related issues.",
                            fontSize = 11.5.sp,
                            color = Color(0xFF64748B),
                            lineHeight = 16.sp
                        )
                    }

                    // Shield Badge on Right
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFF5F3FF),
                        border = BorderStroke(1.5.dp, Color(0xFFD8B4FE)),
                        modifier = Modifier.size(54.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = Color(0xFF7C3AED),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }

                // App Name Card with Copy Button
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFF5F3FF),
                    border = BorderStroke(1.dp, Color(0xFFC084FC)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Apps,
                                contentDescription = null,
                                tint = Color(0xFF7C3AED),
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "App: ${activeApp.name}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF581C87)
                            )
                        }
                        IconButton(
                            onClick = copyAppName,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy App Name",
                                tint = Color(0xFF7C3AED),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // 1. How to Login? Accordion
                HelpAccordionCard(
                    icon = Icons.Default.Login,
                    title = "How to Login?",
                    subtitle = "Steps to sign in to your existing account.",
                    expanded = howToLoginExpanded,
                    onClick = { howToLoginExpanded = !howToLoginExpanded }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        HelpStepRow("1", "Tap the Google One Tap button on the login screen to sign in instantly with your verified Gmail account.")
                        HelpStepRow("2", "Alternatively, choose Email Login to enter your registered email address and password.")
                        HelpStepRow("3", "Upon successful authentication, your active subscriptions, mock test records, and progress load automatically.")
                    }
                }

                // 2. How to Sign Up? Accordion
                HelpAccordionCard(
                    icon = Icons.Default.PersonAdd,
                    title = "How to Sign Up?",
                    subtitle = "Create a new account in the app.",
                    expanded = howToSignUpExpanded,
                    onClick = { howToSignUpExpanded = !howToSignUpExpanded }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        HelpStepRow("1", "Tap 'Create New Account' or 'Sign Up' from the login options.")
                        HelpStepRow("2", "Enter your Full Name, Email Address, and a secure Password (minimum 6 characters).")
                        HelpStepRow("3", "Confirm your password and tap Register. A verification email will be sent to your registered inbox.")
                        HelpStepRow("4", "Sign in using your new credentials to access all tests and study modules.")
                    }
                }

                // 3. Forgot Password / Reset? Accordion
                HelpAccordionCard(
                    icon = Icons.Default.VpnKey,
                    title = "Forgot Password / Reset?",
                    subtitle = "Steps to reset your password.",
                    expanded = forgotPasswordExpanded,
                    onClick = { forgotPasswordExpanded = !forgotPasswordExpanded }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        HelpStepRow("1", "On the Email Login screen, tap 'Forgot Password?'.")
                        HelpStepRow("2", "Enter your registered candidate email address and tap Send Reset Link.")
                        HelpStepRow("3", "Open the secure password reset email sent by Firebase and follow the link to establish a new password.")
                    }
                }

                // 4. Password Rules Accordion
                HelpAccordionCard(
                    icon = Icons.Default.Lock,
                    title = "Password Rules",
                    subtitle = "Password length and requirements.",
                    expanded = passwordRulesExpanded,
                    onClick = { passwordRulesExpanded = !passwordRulesExpanded }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Left/Top: Password Length
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFDCFCE7),
                            border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFF16A34A),
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Column {
                                    Text(
                                        text = "Password Length",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = Color(0xFF14532D)
                                    )
                                    Text(
                                        text = "Minimum 6 characters (Firebase Authentication Standard)",
                                        fontSize = 11.5.sp,
                                        color = Color(0xFF166534)
                                    )
                                }
                            }
                        }

                        // Right/Bottom: Requirements Card
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF5F3FF),
                            border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.Security, null, tint = Color(0xFF7C3AED), modifier = Modifier.size(16.dp))
                                    Text(
                                        text = "Password Security Requirements",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = Color(0xFF581C87)
                                    )
                                }
                                PasswordCheckItem("Standard alphanumeric characters supported")
                                PasswordCheckItem("Secure encrypted hashing via Firebase Auth")
                                PasswordCheckItem("No complex symbol restrictions enforced")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Need more help banner
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFEF3C7),
                    border = BorderStroke(1.dp, Color(0xFFFCD34D)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Info, null, tint = Color(0xFF92400E), modifier = Modifier.size(18.dp))
                        Text(
                            text = "Need more help? Contact us using the options below.",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF78350F)
                        )
                    }
                }

                // Contact Buttons
                if (config.isEmailSupportEnabled) {
                    Button(
                        onClick = {
                            ContactSupportManager.openEmailSupport(
                                context = context,
                                issueCategory = "Login & Account Help",
                                customDetails = "",
                                extraContext = "App: ${activeApp.name}"
                            )
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(44.dp)
                    ) {
                        Icon(Icons.Default.Email, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Send via Email", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }

                if (config.isWhatsAppEnabled) {
                    Button(
                        onClick = {
                            ContactSupportManager.openWhatsAppSupport(
                                context = context,
                                issueCategory = "Login & Account Help",
                                customDetails = "",
                                extraContext = "App: ${activeApp.name}"
                            )
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(44.dp)
                    ) {
                        Icon(painter = painterResource(id = R.drawable.ic_whatsapp), null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Send via WhatsApp", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }

                if (config.isTelegramEnabled) {
                    OutlinedButton(
                        onClick = {
                            ContactSupportManager.openTelegramSupport(context)
                            onDismiss()
                        },
                        border = BorderStroke(1.5.dp, Color(0xFF0088CC)),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(44.dp)
                    ) {
                        Icon(painter = painterResource(id = R.drawable.ic_telegram), null, tint = Color(0xFF0088CC), modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Send via Telegram", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0088CC))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.5.dp, Color(0xFFC084FC)),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White),
                    modifier = Modifier
                        .width(160.dp)
                        .height(40.dp)
                ) {
                    Text(
                        text = "Close",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF581C87)
                    )
                }
            }
        }
    )
}

@Composable
private fun HelpAccordionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    expanded: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, if (expanded) Color(0xFFC084FC) else Color(0xFFE2E8F0)),
        shadowElevation = if (expanded) 3.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color(0xFF7C3AED),
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = title,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1E293B)
                        )
                        Text(
                            text = subtitle,
                            fontSize = 11.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = Color(0xFFB45309),
                    modifier = Modifier.size(20.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column {
                    Spacer(modifier = Modifier.height(10.dp))
                    Divider(color = Color(0xFFF1F5F9))
                    Spacer(modifier = Modifier.height(8.dp))
                    content()
                }
            }
        }
    }
}

@Composable
private fun HelpStepRow(stepNumber: String, instruction: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = Color(0xFFF5F3FF),
            modifier = Modifier.size(20.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = stepNumber,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF7C3AED)
                )
            }
        }
        Text(
            text = instruction,
            fontSize = 12.sp,
            color = Color(0xFF475569),
            modifier = Modifier.weight(1f),
            lineHeight = 16.sp
        )
    }
}

@Composable
private fun PasswordCheckItem(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = Color(0xFF16A34A),
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = text,
            fontSize = 11.5.sp,
            color = Color(0xFF1E293B)
        )
    }
}
