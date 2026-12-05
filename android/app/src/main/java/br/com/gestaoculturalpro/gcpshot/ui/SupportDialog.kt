package br.com.gestaoculturalpro.gcpshot.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import br.com.gestaoculturalpro.gcpshot.R
import br.com.gestaoculturalpro.gcpshot.ui.theme.LocalGcpColors

const val GCP_PIX_KEY =
    "00020126850014br.gov.bcb.pix0136e474b71b-7491-4eac-992f-632652e5a4eb0223DEV GESTAO CULTURAL PRO5204000053039865802BR5915BRUNO ALBERTINI6006BRASIL62200516ChromeExtensions63042B27"
const val GCP_STRIPE_URL = "https://donate.stripe.com/fZu4gzeBSfhbd7451F6Ri00"
const val GCP_SITE_URL = "https://gestaoculturalpro.com.br/"

@Composable
fun SupportDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val gcp = LocalGcpColors.current
    var pixCopied by remember { mutableStateOf(false) }
    var stripeCopied by remember { mutableStateOf(false) }

    fun copyToClipboard(label: String, text: String, onDone: () -> Unit) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        onDone()
        Toast.makeText(context, "$label copiado!", Toast.LENGTH_SHORT).show()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .border(1.dp, gcp.spec.border, RoundedCornerShape(24.dp)),
            shape = RoundedCornerShape(24.dp),
            color = gcp.spec.surface,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = gcp.heartRose,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "APOIE O PROJETO",
                                color = gcp.heartRose,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.sp
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Faça parte dessa construção",
                            style = MaterialTheme.typography.titleLarge,
                            color = gcp.spec.textPrimary
                        )
                        Text(
                            text = "Seu apoio mantém o GCPShot gratuito, independente e em evolução.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = gcp.spec.textSecondary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Fechar", tint = gcp.spec.textSecondary)
                    }
                }

                // Developer Banner
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(gcp.spec.surfaceVariant)
                        .border(1.dp, gcp.spec.border, RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_gcpshot_brand),
                        contentDescription = "GCPShot",
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Desenvolvido por Bruno Albertini",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            color = gcp.spec.textPrimary
                        )
                        Text(
                            text = "Gestão Cultural Pro · Sem anúncios",
                            fontSize = 12.sp,
                            color = gcp.heartRose,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // PIX Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(gcp.spec.surfaceVariant)
                        .border(1.dp, gcp.spec.border, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "PIX · BRASIL",
                        color = gcp.heartRose,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.9.sp,
                        modifier = Modifier.align(Alignment.Start)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White)
                            .padding(10.dp)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.qr_pix),
                            contentDescription = "QR Code PIX Gestão Cultural Pro",
                            modifier = Modifier.size(168.dp)
                        )
                    }
                    Text(
                        text = "Escaneie com o aplicativo do seu banco ou copie a chave abaixo.",
                        fontSize = 12.sp,
                        color = gcp.spec.textSecondary
                    )
                    Button(
                        onClick = { copyToClipboard("Chave PIX", GCP_PIX_KEY) { pixCopied = true } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = gcp.spec.accent)
                    ) {
                        Icon(
                            if (pixCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (pixCopied) "Chave PIX copiada!" else "Copiar PIX", fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = GCP_PIX_KEY,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = gcp.spec.textSecondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(gcp.spec.background.copy(alpha = 0.7f))
                            .padding(10.dp)
                    )
                }

                // Stripe Internacional Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    gcp.spec.surfaceVariant,
                                    gcp.heartRose.copy(alpha = 0.08f)
                                )
                            )
                        )
                        .border(1.dp, gcp.spec.border, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "STRIPE · INTERNACIONAL",
                        color = gcp.heartRose,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.9.sp
                    )
                    Text(
                        text = "Contribua com qualquer valor pelo checkout seguro do Stripe.",
                        fontSize = 13.sp,
                        color = gcp.spec.textSecondary
                    )
                    Button(
                        onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GCP_STRIPE_URL)))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = gcp.spec.surface)
                    ) {
                        Icon(Icons.Rounded.CreditCard, contentDescription = null, tint = gcp.spec.textPrimary, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Contribuir via Stripe", color = gcp.spec.textPrimary, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = gcp.spec.textSecondary, modifier = Modifier.size(15.dp))
                    }
                    OutlinedButton(
                        onClick = { copyToClipboard("Link Stripe", GCP_STRIPE_URL) { stripeCopied = true } },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            if (stripeCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            tint = gcp.heartRose,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (stripeCopied) "Link copiado!" else "Copiar link do Stripe",
                            color = gcp.heartRose,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Text(
                    text = "O apoio é voluntário. Todas as funções do aplicativo estão disponíveis gratuitamente.",
                    fontSize = 11.5.sp,
                    color = gcp.spec.textSecondary
                )
            }
        }
    }
}
